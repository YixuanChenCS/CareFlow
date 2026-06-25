package com.pm.billingservice.grpc;

import billing.BillingRequest;
import billing.BillingResponse;
import billing.BillingServiceGrpc;
import com.pm.billingservice.entity.BillingAccount;
import com.pm.billingservice.entity.BillingCreationSource;
import com.pm.billingservice.service.BillingAccountService;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@GrpcService
public class BillingGrpcService extends BillingServiceGrpc.BillingServiceImplBase {
    private static final Logger log = LoggerFactory.getLogger(BillingGrpcService.class);
    private final BillingAccountService billingAccountService;

    public BillingGrpcService(BillingAccountService billingAccountService) {
        this.billingAccountService = billingAccountService;
    }

    @Override
    public void createBillingAccount(BillingRequest billingRequest, StreamObserver<BillingResponse> responseObserver) {

        log.info("createBillingAccount request received {}", billingRequest.toString());

        BillingAccount account = billingAccountService.createOrGetAccount(
                billingRequest.getPatientId(),
                billingRequest.getName(),
                billingRequest.getEmail(),
                BillingCreationSource.GRPC
        );

        BillingResponse response = BillingResponse.newBuilder()
                .setAccountId(account.getId())
                .setStatus(account.getStatus().name())
                .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
}
