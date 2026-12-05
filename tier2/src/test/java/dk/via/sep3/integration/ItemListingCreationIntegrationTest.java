package dk.via.sep3.integration;

import com.google.protobuf.Empty;
import dk.via.sep3.generated.AddItemListingRequest;
import dk.via.sep3.generated.Category;
import dk.via.sep3.generated.ItemListingServiceGrpc;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ItemListingCreationIntegrationTest {

    private static final AtomicReference<AddItemListingRequest> RECEIVED_REQUEST = new AtomicReference<>();
    private static Server grpcServer;

    @Value("${local.server.port}")
    private int httpPort;

    @DynamicPropertySource
    static void configureGrpcTarget(DynamicPropertyRegistry registry) {
        startGrpcServer();
        registry.add("wolfbazaar.grpc.target", () -> "127.0.0.1:" + grpcServer.getPort());
    }

    @Test
    void one_postValidListingReturnsCreatedAndSendsMappedGrpcRequest() throws Exception {
        String requestBody = """
                {"itemName":"Winter Coat","description":"Warm wool jacket for cold days","price":75,
                "categories":["CLOTHING"],"imageList":[{"name":"coat.png","filetype":"PNG",
                "width":2,"height":1,"data":"AQID"}],"ownerId":7}
                """;
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + httpPort + "/api/item"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient().send(
                request, HttpResponse.BodyHandlers.ofString());

        assertEquals(201, response.statusCode());

        AddItemListingRequest grpcRequest = RECEIVED_REQUEST.get();
        assertNotNull(grpcRequest);
        assertEquals("Winter Coat", grpcRequest.getItemName());
        assertEquals("Warm wool jacket for cold days", grpcRequest.getDescription());
        assertEquals(75, grpcRequest.getPrice());
        assertEquals(7, grpcRequest.getOwnerId());
        assertEquals(List.of(Category.CLOTHING), grpcRequest.getCategoriesList());
        assertEquals(1, grpcRequest.getImagesCount());
        assertEquals("coat.png", grpcRequest.getImages(0).getName());
        assertEquals(2, grpcRequest.getImages(0).getWidth());
        assertEquals(1, grpcRequest.getImages(0).getHeight());
        assertArrayEquals(new byte[]{1, 2, 3}, grpcRequest.getImages(0).getData().toByteArray());
    }

    @AfterAll
    static void stopGrpcServer() throws InterruptedException {
        if (grpcServer != null) {
            grpcServer.shutdownNow();
            grpcServer.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private static void startGrpcServer() {
        try {
            grpcServer = ServerBuilder.forPort(0)
                    .addService(new ItemListingServiceGrpc.ItemListingServiceImplBase() {
                        @Override
                        public void addItemListing(
                                AddItemListingRequest request, StreamObserver<Empty> responseObserver) {
                            RECEIVED_REQUEST.set(request);
                            responseObserver.onNext(Empty.getDefaultInstance());
                            responseObserver.onCompleted();
                        }
                    })
                    .build()
                    .start();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not start test gRPC server", e);
        }
    }
}