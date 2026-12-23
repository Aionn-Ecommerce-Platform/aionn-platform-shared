package com.aionn.platform.infrastructure.outbox;

import com.aionn.sharedkernel.domain.model.DomainEvent;
import com.aionn.sharedkernel.domain.model.EventEnvelope;
import com.aionn.contracts.event.IntegrationEvent;
import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;





@Aspect
@Component
@EnableAspectJAutoProxy(proxyTargetClass = true)
class OutboxConsumerInboxAspect {

    private final OutboxEventRepository repository;
    private final TransactionTemplate transactionTemplate;

    OutboxConsumerInboxAspect(OutboxEventRepository repository,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Around("@annotation(org.springframework.context.event.EventListener)")
    Object consumeOnce(ProceedingJoinPoint joinPoint) throws Throwable {
        String eventId = eventId(joinPoint.getArgs());
        if (eventId == null) {
            return joinPoint.proceed();
        }

        String consumerId = consumerId(joinPoint);
        try {
            return transactionTemplate.execute(status -> {
                // Atomic claim: INSERT ... ON CONFLICT DO NOTHING. A concurrent consumer of the
                // same event blocks on the unique index until this transaction ends and then
                // gets 0 inserted rows, so the event is handled exactly once even without a
                // prior SELECT (which could not distinguish "not processed" from "in flight").
                if (!repository.tryClaim(consumerId, eventId)) {
                    return null;
                }
                try {
                    return joinPoint.proceed();
                } catch (Throwable throwable) {
                    // Roll back the claim together with the listener's writes so the event can be
                    // redelivered and processed again (Kafka retry / DLT).
                    status.setRollbackOnly();
                    throw new ListenerInvocationException(throwable);
                }
            });
        } catch (ListenerInvocationException exception) {
            throw exception.getCause();
        }
    }

    private static String eventId(Object[] arguments) {
        if (arguments.length != 1) {
            return null;
        }
        if (arguments[0] instanceof IntegrationEvent event) {
            return event.eventId();
        }
        if (arguments[0] instanceof EventEnvelope envelope) {
            return envelope.eventId();
        }
        if (arguments[0] instanceof DomainEvent) {
            return OutboxEventContext.currentEventId();
        }
        return null;
    }

    private static String consumerId(ProceedingJoinPoint joinPoint) {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        Class<?> targetType = AopUtils.getTargetClass(joinPoint.getTarget());
        Method specificMethod = AopUtils.getMostSpecificMethod(method, targetType);
        Class<?> parameterType = specificMethod.getParameterTypes()[0];
        return targetType.getName() + "#" + specificMethod.getName() + "(" + parameterType.getName() + ")";
    }

    private static final class ListenerInvocationException extends RuntimeException {
        private ListenerInvocationException(Throwable cause) {
            super(cause);
        }
    }
}
