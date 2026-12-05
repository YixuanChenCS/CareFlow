package com.pm.billingservice;

import billing.BillingRequest;
import billing.BillingResponse;
import billing.BillingServiceGrpc;
import com.pm.billingservice.grpc.BillingGrpcService;
import com.pm.billingservice.repository.BillingAccountRepository;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

/** Real HTTP/2 RPCs through the C++ process into the application service and database. */
@SpringBootTest
@EnabledIfSystemProperty(named = "careflow.proxy.binary", matches = ".+")
class ProxyGrpcIntegrationTest {
    @Autowired BillingGrpcService billingService;
    @Autowired BillingAccountRepository accounts;

    @Test
    void forwardsRpcPersistsAccountAndSurvivesBackendLoss() throws Exception {
        Server first = ServerBuilder.forPort(0).addService(billingService).build().start();
        Server second = ServerBuilder.forPort(0).addService(billingService).build().start();
        Process proxy = null;
        int port;
        try (ServerSocket reservation = new ServerSocket(0)) {
            port = reservation.getLocalPort();
        }
        try {
            proxy = new ProcessBuilder(Path.of(System.getProperty("careflow.proxy.binary")).toAbsolutePath().toString(),
                    Integer.toString(port), "127.0.0.1:" + first.getPort(), "127.0.0.1:" + second.getPort())
                    .inheritIO().start();
            String patient = UUID.randomUUID().toString();
            BillingResponse initial = eventuallyCall(port, patient);
            assertEquals("ACTIVE", initial.getStatus());
            assertEquals(initial.getAccountId(), accounts.findByPatientId(patient).orElseThrow().getId());
            assertEquals(initial.getAccountId(), eventuallyCall(port, patient).getAccountId());

            first.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
            String afterFailure = UUID.randomUUID().toString();
            BillingResponse failover = eventuallyCall(port, afterFailure);
            assertEquals("ACTIVE", failover.getStatus());
            assertEquals(failover.getAccountId(), accounts.findByPatientId(afterFailure).orElseThrow().getId());
        } finally {
            if (proxy != null) {
                proxy.destroy();
                if (!proxy.waitFor(5, TimeUnit.SECONDS)) proxy.destroyForcibly();
            }
            first.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
            second.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private BillingResponse eventuallyCall(int port, String patient) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        RuntimeException last = null;
        while (System.nanoTime() < deadline) {
            ManagedChannel channel = ManagedChannelBuilder.forAddress("127.0.0.1", port).usePlaintext().build();
            try {
                return BillingServiceGrpc.newBlockingStub(channel).withDeadlineAfter(2, TimeUnit.SECONDS)
                        .createBillingAccount(BillingRequest.newBuilder().setPatientId(patient)
                                .setName("Proxy integration").setEmail(patient + "@example.test").build());
            } catch (RuntimeException error) {
                last = error;
            } finally {
                channel.shutdownNow().awaitTermination(3, TimeUnit.SECONDS);
            }
            Thread.sleep(100);
        }
        throw new AssertionError("RPC through C++ proxy did not succeed", last);
    }
}
