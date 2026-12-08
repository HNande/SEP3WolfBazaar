package dk.via.sep3.integration;

import com.google.protobuf.ByteString;
import com.google.protobuf.Empty;
import dk.via.sep3.dto.ItemListingResponseDTO;
import dk.via.sep3.entities.Member;
import dk.via.sep3.generated.AddItemListingRequest;
import dk.via.sep3.generated.Category;
import dk.via.sep3.generated.Image;
import dk.via.sep3.generated.ImageFileType;
import dk.via.sep3.generated.ItemListingServiceGrpc;
import dk.via.sep3.repository.ItemListingRepository;
import dk.via.sep3.repository.MemberRepository;
import dk.via.sep3.service.DataItemListingService;
import dk.via.sep3.support.TestImages;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.LocalGrpcServerPort;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "spring.grpc.server.port=0",
        "server.port=0",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ItemListingCreationIntegrationTest {

    private static final String DATABASE_NAME = "wolfbazaar_it_"
            + UUID.randomUUID().toString().replace("-", "");
    private static final Path IMAGE_DIRECTORY = Path.of(
            System.getProperty("java.io.tmpdir"), "wolfbazaar-item-listing-it-" + UUID.randomUUID());

    @LocalGrpcServerPort
    private int grpcPort;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private ItemListingRepository itemListingRepository;

    @Autowired
    private DataItemListingService itemListingService;

    @DynamicPropertySource
    static void configureIntegrationTest(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> "jdbc:h2:mem:" + DATABASE_NAME + ";DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("wolfbazaar.images.dir", IMAGE_DIRECTORY::toString);
    }

    @Test
    void one_createItemListingPersistsListingAndImageOverGrpc() {
        Member owner = memberRepository.save(
                new Member("Ada", "Lovelace", "ada-" + UUID.randomUUID(), "secret", "ada@example.com"));
        byte[] imageBytes = TestImages.png(4, 3);
        Image image = Image.newBuilder()
                .setName("coat.png")
                .setFiletype(ImageFileType.PNG)
                .setWidth(4)
                .setHeight(3)
                .setData(ByteString.copyFrom(imageBytes))
                .build();
        AddItemListingRequest request = AddItemListingRequest.newBuilder()
                .setItemName("Winter coat")
                .setDescription("Warm wool coat")
                .setPrice(75)
                .setOwnerId(owner.getMemberId())
                .addCategories(Category.CLOTHING)
                .addImages(image)
                .build();

        ManagedChannel channel = ManagedChannelBuilder.forAddress("localhost", grpcPort)
                .usePlaintext()
                .build();
        try {
            Empty response = ItemListingServiceGrpc.newBlockingStub(channel).addItemListing(request);
            assertEquals(Empty.getDefaultInstance(), response);
        } finally {
            channel.shutdownNow();
        }

        assertEquals(1, itemListingRepository.count());
        int createdId = itemListingRepository.findAll().get(0).getItemId();
        ItemListingResponseDTO created = itemListingService.getItemById(createdId).orElseThrow();

        assertEquals("Winter coat", created.itemName());
        assertEquals("Warm wool coat", created.description());
        assertEquals(75, created.price());
        assertEquals(owner.getMemberId(), created.ownerId());
        assertEquals(List.of(Category.CLOTHING), created.categoryList());
        assertEquals(1, created.imageList().size());
        assertEquals("coat.png", created.imageList().get(0).name());
        assertEquals(4, created.imageList().get(0).width());
        assertEquals(3, created.imageList().get(0).height());
        assertArrayEquals(imageBytes, created.imageList().get(0).data());
    }

    @AfterAll
    static void removeTemporaryImages() throws IOException {
        if (Files.exists(IMAGE_DIRECTORY)) {
            try (Stream<Path> paths = Files.walk(IMAGE_DIRECTORY)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }
}