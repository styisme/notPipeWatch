package io.github.gohoski.notpipe.util;

import android.os.Handler;
import android.os.Looper;
import android.os.Process;

import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs one background operation and delivers its callbacks on the main thread. */
public abstract class LegacyTask<Params, Progress, Result> {
    public enum Status {
        PENDING, RUNNING, FINISHED
    }

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final Executor EXECUTOR = new ThreadPoolExecutor(
            0,
            Integer.MAX_VALUE,
            30L,
            TimeUnit.SECONDS,
            new SynchronousQueue<Runnable>(),
            new ThreadFactory() {
                private final AtomicInteger count = new AtomicInteger(1);
                @Override
                public Thread newThread(Runnable r) {
                    return new Thread(r, "LegacyTask #" + count.getAndIncrement());
                }
            }
    );

    private volatile Status status = Status.PENDING;
    private volatile boolean cancelled;
    private FutureTask<Result> future;

    /** @return the current task status */
    public final Status getStatus() {
        return status;
    }

    /** @return whether cancellation was requested */
    public final boolean isCancelled() {
        return cancelled;
    }

    /**
     * @param mayInterruptIfRunning whether to interrupt the background thread
     * @return whether this call cancelled the task before its result callback began
     */
    public final synchronized boolean cancel(boolean mayInterruptIfRunning) {
        if (future == null || cancelled) return false;
        cancelled = true;
        future.cancel(mayInterruptIfRunning);
        return true;
    }

    /**
     * Starts the task once, from the main thread.
     * @param params arguments for the background operation
     * @return this task
     */
    public final LegacyTask<Params, Progress, Result> execute(final Params... params) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new IllegalStateException("LegacyTask must be started on the main thread");
        }
        if (status != Status.PENDING) {
            throw new IllegalStateException("LegacyTask can only be executed once");
        }

        FutureTask<Result> work = new FutureTask<Result>(new Callable<Result>() {
            public Result call() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                return isCancelled() ? null : doInBackground(params);
            }
        }) {
            @Override
            protected void done() {
                try {
                    postResult(get(), null);
                } catch (CancellationException e) {
                    postResult(null, null);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    postResult(null, e);
                } catch (ExecutionException e) {
                    postResult(null, e.getCause());
                }
            }
        };

        synchronized (this) {
            future = work;
            status = Status.RUNNING;
        }
        onPreExecute();
        EXECUTOR.execute(work);
        return this;
    }

    protected abstract Result doInBackground(Params... params);

    protected void onPreExecute() {
    }

    protected void onPostExecute(Result result) {
    }

    protected void onProgressUpdate(Progress... values) {
    }

    protected void onCancelled() {
    }

    /** 后台抛出未捕获异常时回调，默认什么也不做。 */
    protected void onBackgroundError(Throwable error) {
    }

    protected final void publishProgress(final Progress... values) {
        if (cancelled) return;
        MAIN_HANDLER.post(new Runnable() {
            public void run() {
                if (!cancelled && status == Status.RUNNING) {
                    onProgressUpdate(values);
                }
            }
        });
    }

    private void postResult(final Result result, final Throwable error) {
        MAIN_HANDLER.post(new Runnable() {
            public void run() {
                synchronized (LegacyTask.this) {
                    future = null;
                }
                try {
                    if (cancelled) {
                        onCancelled();
                    } else if (error != null) {
                        // 这里原本直接 throw，等于把后台任何一个没被内部 catch 的异常
                        // 变成主线程崩溃。改成记日志 + 交给可选的 onBackgroundError，
                        // 让"某次请求失败"只表现为这一屏没数据，而不是整个应用退出。
                        android.util.Log.e("LegacyTask", "doInBackground failed", error);
                        onBackgroundError(error);
                    } else {
                        onPostExecute(result);
                    }
                } catch (Throwable t) {
                    // onPostExecute 自己抛异常也不能连累进程
                    android.util.Log.e("LegacyTask", "callback failed", t);
                } finally {
                    status = Status.FINISHED;
                }
            }
        });
    }
}
