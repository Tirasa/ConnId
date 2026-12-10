/*
 * ====================
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.
 *
 * Copyright 2026 ConnId. All rights reserved.
 *
 * The contents of this file are subject to the terms of the Common Development
 * and Distribution License("CDDL") (the "License").  You may not use this file
 * except in compliance with the License.
 *
 * You can obtain a copy of the License at
 * http://opensource.org/licenses/cddl1.php
 * See the License for the specific language governing permissions and limitations
 * under the License.
 *
 * When distributing the Covered Code, include this CDDL Header Notice in each file
 * and include the License file at http://opensource.org/licenses/cddl1.php.
 * If applicable, add the following below this CDDL Header, with the fields
 * enclosed by brackets [] replaced by your own identifying information:
 * "Portions Copyrighted [year] [name of copyright owner]"
 * ====================
 */
package org.identityconnectors.common.script.groovy;

import groovy.lang.Closure;
import java.lang.ref.Cleaner;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.ScheduledExecutorService;
import java.util.stream.BaseStream;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import org.codehaus.groovy.runtime.typehandling.DefaultTypeTransformation;
import org.kohsuke.groovy.sandbox.GroovyInterceptor;

/**
 * Wraps the sandbox interceptor to extend its protection to asynchronous executions.
 * <p>
 * The Groovy sandbox tracks the active interceptor with an {@link InheritableThreadLocal}, so
 * threads created by the script are covered, but the worker threads of an
 * {@link java.util.concurrent.Executor} created elsewhere are not. This interceptor delegates all
 * checks to the wrapped sandbox interceptor and registers itself on the worker thread while the
 * submitted task or callback runs, mirroring what newer versions of the Groovy sandbox do.
 * </p>
 * <p>
 * The same protection is applied to callbacks supplied to {@link CompletionStage}, parallel
 * streams and stream factories, stream collectors, {@link ExecutorCompletionService},
 * {@link ForkJoinTask} and {@link Cleaner}.
 * </p>
 */
final class SandboxInterceptorWrapper extends GroovyInterceptor {

    private final GroovyInterceptor delegate;

    SandboxInterceptorWrapper(final GroovyInterceptor delegate) {
        this.delegate = delegate;
    }

    @Override
    public Object onMethodCall(
            final Invoker invoker,
            final Object receiver,
            final String method,
            final Object... args) throws Throwable {

        if (receiver instanceof Class) {
            Class<?> clazz = (Class<?>) receiver;
            if (isAsyncStaticReceiver(clazz)) {
                wrapAsyncArguments(resolveStaticMethod(clazz, method, args), args);
            }
        } else if (isAsyncReceiver(receiver)) {
            wrapAsyncArguments(resolveMethod(receiver, method, args), args);
        }

        if (receiver instanceof Executor && "execute".equals(method) && args.length > 0) {
            args[0] = wrapRunnable(args[0]);
        }
        if (receiver instanceof ExecutorService) {
            if ("submit".equals(method) && args.length > 0) {
                args[0] = wrapTask(args[0]);
            }
            if (("invokeAll".equals(method) || "invokeAny".equals(method))
                    && args.length > 0 && args[0] instanceof Collection) {
                args[0] = wrapTasks((Collection<?>) args[0]);
            }
        }
        if (receiver instanceof ScheduledExecutorService
                && ("schedule".equals(method)
                        || "scheduleAtFixedRate".equals(method)
                        || "scheduleWithFixedDelay".equals(method))
                && args.length > 0) {
            args[0] = wrapTask(args[0]);
        }

        return delegate.onMethodCall(invoker, receiver, method, args);
    }

    @Override
    public Object onNewInstance(
            final Invoker invoker,
            final Class receiver,
            final Object... args) throws Throwable {

        if (Thread.class.isAssignableFrom(receiver) && args.length > 0) {
            args[0] = wrapRunnable(args[0]);
        }
        return delegate.onNewInstance(invoker, receiver, args);
    }

    @Override
    public Object onStaticCall(
            final Invoker invoker,
            final Class receiver,
            final String method,
            final Object... args) throws Throwable {

        if (isAsyncStaticReceiver(receiver)) {
            wrapAsyncArguments(resolveStaticMethod(receiver, method, args), args);
        }
        return delegate.onStaticCall(invoker, receiver, method, args);
    }

    @Override
    public Object onSuperCall(
            final Invoker invoker,
            final Class senderType,
            final Object receiver,
            final String method,
            final Object... args) throws Throwable {

        return delegate.onSuperCall(invoker, senderType, receiver, method, args);
    }

    @Override
    public void onSuperConstructor(
            final Invoker invoker,
            final Class receiver,
            final Object... args) throws Throwable {

        delegate.onSuperConstructor(invoker, receiver, args);
    }

    @Override
    public Object onGetProperty(
            final Invoker invoker,
            final Object receiver,
            final String property) throws Throwable {

        return delegate.onGetProperty(invoker, receiver, property);
    }

    @Override
    public Object onSetProperty(
            final Invoker invoker,
            final Object receiver,
            final String property,
            final Object value) throws Throwable {

        return delegate.onSetProperty(invoker, receiver, property, value);
    }

    @Override
    public Object onGetAttribute(
            final Invoker invoker,
            final Object receiver,
            final String attribute) throws Throwable {

        return delegate.onGetAttribute(invoker, receiver, attribute);
    }

    @Override
    public Object onSetAttribute(
            final Invoker invoker,
            final Object receiver,
            final String attribute,
            final Object value) throws Throwable {

        return delegate.onSetAttribute(invoker, receiver, attribute, value);
    }

    @Override
    public Object onGetArray(
            final Invoker invoker,
            final Object receiver,
            final Object index) throws Throwable {

        return delegate.onGetArray(invoker, receiver, index);
    }

    @Override
    public Object onSetArray(
            final Invoker invoker,
            final Object receiver,
            final Object index,
            final Object value) throws Throwable {

        return delegate.onSetArray(invoker, receiver, index, value);
    }

    private static boolean isAsyncReceiver(final Object receiver) {
        if (receiver instanceof CompletionStage
                || receiver instanceof ExecutorCompletionService
                || receiver instanceof Cleaner) {
            return true;
        }
        return receiver instanceof BaseStream && ((BaseStream<?, ?>) receiver).isParallel();
    }

    private static boolean isAsyncStaticReceiver(final Class<?> receiver) {
        return CompletionStage.class.isAssignableFrom(receiver)
                || BaseStream.class.isAssignableFrom(receiver)
                || receiver == ForkJoinTask.class
                || receiver == Collectors.class
                || receiver == Collector.class;
    }

    private static Method resolveMethod(final Object receiver, final String name, final Object[] args) {
        return resolve(receiver.getClass().getMethods(), name, args, false);
    }

    private static Method resolveStaticMethod(final Class<?> receiver, final String name, final Object[] args) {
        return resolve(receiver.getMethods(), name, args, true);
    }

    private static Method resolve(
            final Method[] methods,
            final String name,
            final Object[] args,
            final boolean staticOnly) {

        Method best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Method method : methods) {
            if (!method.getName().equals(name) || method.getParameterCount() != args.length) {
                continue;
            }
            if (Modifier.isStatic(method.getModifiers()) != staticOnly) {
                continue;
            }

            int score = 0;
            Class<?>[] types = method.getParameterTypes();
            for (int i = 0; i < types.length; i++) {
                if (args[i] == null) {
                    score += 1;
                } else if (types[i].isInstance(args[i])) {
                    score += 3;
                } else if (args[i] instanceof Closure && types[i].isInterface()) {
                    score += 1;
                } else {
                    score -= 1;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best = method;
            }
        }
        return best;
    }

    private void wrapAsyncArguments(final Method method, final Object[] args) {
        if (method == null || args.length == 0) {
            return;
        }
        Class<?>[] types = method.getParameterTypes();
        for (int i = 0; i < args.length && i < types.length; i++) {
            Class<?> type = types[i];
            if (isFunctionalInterface(type)
                    && !Executor.class.isAssignableFrom(type)
                    && (args[i] instanceof Closure || type.isInstance(args[i]))) {
                args[i] = wrapCallback(type, args[i]);
            }
        }
    }

    private static boolean isFunctionalInterface(final Class<?> type) {
        if (!type.isInterface()) {
            return false;
        }
        int abstractMethods = 0;
        for (Method method : type.getMethods()) {
            if (Modifier.isAbstract(method.getModifiers()) && method.getDeclaringClass() != Object.class) {
                abstractMethods++;
            }
        }
        return abstractMethods == 1;
    }

    private Object wrapCallback(final Class<?> type, final Object target) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return invokeObjectMethod(proxy, method, args, target);
            }
            return runWithInterceptor(() -> invokeTarget(target, method, args));
        };
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler);
    }

    private static Object invokeObjectMethod(
            final Object proxy,
            final Method method,
            final Object[] args,
            final Object target) {

        switch (method.getName()) {
            case "equals":
                return proxy == args[0];
            case "hashCode":
                return System.identityHashCode(proxy);
            case "toString":
                return target.toString();
            default:
                throw new UnsupportedOperationException(method.getName());
        }
    }

    private static Object invokeTarget(
            final Object target,
            final Method method,
            final Object[] args) throws Throwable {

        if (target instanceof Closure) {
            Object result = ((Closure<?>) target).call(args == null ? new Object[0] : args);
            return convertResult(result, method.getReturnType());
        }
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static Object convertResult(final Object result, final Class<?> returnType) {
        if (returnType == void.class || returnType == Void.class) {
            return null;
        }
        return DefaultTypeTransformation.castToType(result, returnType);
    }

    private Object wrapTasks(final Collection<?> tasks) {
        return tasks.stream().map(this::wrapTask).collect(Collectors.toList());
    }

    private Object wrapTask(final Object task) {
        // Preserve the Callable contract when the task supports it: replacing it with a Runnable
        // would change the invoked overload and discard the task result.
        if (task instanceof Callable) {
            return wrap((Callable<?>) task);
        }
        if (task instanceof Runnable) {
            return wrap((Runnable) task);
        }
        return task;
    }

    private Object wrapRunnable(final Object task) {
        if (task instanceof Runnable) {
            return wrap((Runnable) task);
        }
        return task;
    }

    private Runnable wrap(final Runnable runnable) {
        return () -> {
            try {
                runWithInterceptor(() -> {
                    runnable.run();
                    return null;
                });
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private <V> Callable<V> wrap(final Callable<V> callable) {
        return () -> {
            try {
                return (V) runWithInterceptor(callable::call);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Exception e) {
                throw e;
            } catch (Throwable e) {
                throw new ExecutionException(e);
            }
        };
    }

    private Object runWithInterceptor(final ThrowingSupplier action) throws Throwable {
        List<GroovyInterceptor> current = GroovyInterceptor.getApplicableInterceptors();
        if (current.size() == 1 && current.get(0) == this) {
            return action.get();
        }

        // A pooled thread may still carry the interceptor inherited when it was created; make sure
        // that the sandbox which created the callback is the one enforcing the checks.
        GroovyInterceptor previous = current.isEmpty() ? null : current.get(0);
        if (previous != null) {
            previous.unregister();
        }
        register();
        try {
            return action.get();
        } finally {
            unregister();
            if (previous != null) {
                previous.register();
            }
        }
    }

    @FunctionalInterface
    private interface ThrowingSupplier {

        Object get() throws Throwable;
    }
}
