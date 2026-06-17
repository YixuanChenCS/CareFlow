package com.pm.patientservice.aspects;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class PatientServiceMetrics {

    private final MeterRegistry meterRegistry;

    public PatientServiceMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Around("execution(* com.pm.patientservice.service.PatientService.getPatients(int, int, String, String, String))")
    public Object monitorGetPatients(ProceedingJoinPoint joinPoint) throws Throwable {
        Timer.Sample sample = Timer.start(meterRegistry);

        try {
            meterRegistry.counter("custom.patient.getPatients.request").increment();
            return joinPoint.proceed();
        } finally {
            sample.stop(meterRegistry.timer("custom.patient.getPatients.duration"));
        }
    }
}
