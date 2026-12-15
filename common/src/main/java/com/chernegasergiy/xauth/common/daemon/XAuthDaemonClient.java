package com.chernegasergiy.xauth.common.daemon;

import com.chernegasergiy.xauth.common.config.XAuthConfig;
import com.chernegasergiy.xauth.common.exception.AuthStepException;
import com.chernegasergiy.xauth.common.exception.DaemonUnavailableException;
import com.chernegasergiy.xauth.grpc.AuthErrorCode;
import com.chernegasergiy.xauth.grpc.AuthServiceGrpc;
import com.chernegasergiy.xauth.grpc.AuthStepRequest;
import com.chernegasergiy.xauth.grpc.AuthStepResponse;
import com.chernegasergiy.xauth.grpc.EndSessionRequest;
import com.chernegasergiy.xauth.grpc.EndSessionResponse;
import com.chernegasergiy.xauth.grpc.ForcePasswordChangeRequest;
import com.chernegasergiy.xauth.grpc.ForcePasswordChangeResponse;
import com.chernegasergiy.xauth.grpc.PlayerInfoRequest;
import com.chernegasergiy.xauth.grpc.PlayerInfoResponse;
import com.chernegasergiy.xauth.grpc.SessionRequest;
import com.chernegasergiy.xauth.grpc.SessionResponse;
import io.grpc.ChannelCredentials;
import io.grpc.Grpc;
import io.grpc.InsecureChannelCredentials;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.TlsChannelCredentials;
import io.grpc.stub.StreamObserver;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/**
 * Non-blocking unary gRPC client for xauthd. Futures complete on gRPC threads, never on the main thread.
 */
public final class XAuthDaemonClient implements AutoCloseable {

    private final XAuthConfig config;
    private final ManagedChannel channel;
    private final AuthServiceGrpc.AuthServiceStub stub;

    public XAuthDaemonClient(XAuthConfig config) throws IOException {
        this.config = config;
        this.channel = Grpc.newChannelBuilder(config.grpcAddress(), credentials(config.tlsCaCert())).build();
        this.stub = AuthServiceGrpc.newStub(channel);
    }

    private static ChannelCredentials credentials(String caCertPath) throws IOException {
        if (caCertPath == null || caCertPath.isBlank()) {
            return InsecureChannelCredentials.create();
        }
        return TlsChannelCredentials.newBuilder().trustManager(new File(caCertPath)).build();
    }

    /**
     * @return a stub without a deadline, for the long-lived {@code ConnectServer} stream.
     */
    AuthServiceGrpc.AuthServiceStub streamingStub() {
        return stub;
    }

    public CompletableFuture<AuthStepResponse> processAuthStep(
            String username, String ipAddress, String stepType, String inputData, String flowToken) {
        AuthStepRequest request = AuthStepRequest.newBuilder()
                .setUsername(username)
                .setIpAddress(ipAddress)
                .setServerId(config.serverId())
                .setStepType(stepType)
                .setInputData(inputData)
                .setFlowToken(flowToken)
                .build();
        return call((s, observer) -> s.processAuthStep(request, observer));
    }

    public CompletableFuture<SessionResponse> validateSession(String sessionToken, String ipAddress) {
        SessionRequest request = SessionRequest.newBuilder()
                .setSessionToken(sessionToken)
                .setIpAddress(ipAddress)
                .build();
        return call((s, observer) -> s.validateSession(request, observer));
    }

    public CompletableFuture<EndSessionResponse> endSession(String username, String sessionToken) {
        EndSessionRequest request = EndSessionRequest.newBuilder()
                .setUsername(username)
                .setSessionToken(sessionToken)
                .build();
        return call((s, observer) -> s.endSession(request, observer));
    }

    public CompletableFuture<PlayerInfoResponse> getPlayerInfo(String targetUsername, String requestorId) {
        PlayerInfoRequest request = PlayerInfoRequest.newBuilder()
                .setTargetUsername(targetUsername)
                .setRequestorId(requestorId)
                .build();
        return call((s, observer) -> s.getPlayerInfo(request, observer));
    }

    public CompletableFuture<ForcePasswordChangeResponse> forcePasswordChange(String targetUsername, boolean immediateKick) {
        ForcePasswordChangeRequest request = ForcePasswordChangeRequest.newBuilder()
                .setTargetUsername(targetUsername)
                .setImmediateKick(immediateKick)
                .build();
        return call((s, observer) -> s.forcePasswordChange(request, observer));
    }

    private <T> CompletableFuture<T> call(BiConsumer<AuthServiceGrpc.AuthServiceStub, StreamObserver<T>> rpc) {
        CompletableFuture<T> future = new CompletableFuture<>();
        AuthServiceGrpc.AuthServiceStub deadlineStub =
                stub.withDeadlineAfter(Math.max(1, config.requestTimeoutSeconds()), TimeUnit.SECONDS);
        rpc.accept(deadlineStub, new StreamObserver<>() {
            @Override
            public void onNext(T value) {
                future.complete(value);
            }

            @Override
            public void onError(Throwable error) {
                future.completeExceptionally(translate(error));
            }

            @Override
            public void onCompleted() {
            }
        });
        return future;
    }

    private static RuntimeException translate(Throwable error) {
        Status status = Status.fromThrowable(error);
        String description = status.getDescription();
        String message = description != null && !description.isEmpty() ? description : "gRPC status " + status.getCode();
        return switch (status.getCode()) {
            case UNAVAILABLE, DEADLINE_EXCEEDED -> new DaemonUnavailableException(message, error);
            default -> new AuthStepException(message, status.getCode().value(), AuthErrorCode.AUTH_ERROR_NONE);
        };
    }

    @Override
    public void close() {
        channel.shutdown();
        try {
            if (!channel.awaitTermination(2, TimeUnit.SECONDS)) {
                channel.shutdownNow();
            }
        } catch (InterruptedException e) {
            channel.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
