package dk.via.sep3.client;

import com.google.protobuf.Empty;
import dk.via.sep3.dto.ItemListingJsonDTO;
import dk.via.sep3.dto.ItemSearchCriteriaDTO;
import dk.via.sep3.exception.InvalidRequestException;
import dk.via.sep3.exception.UpstreamException;
import dk.via.sep3.generated.*;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class ItemListingGrpcClientTest {

    private ItemListingServiceGrpc.ItemListingServiceBlockingStub stub;
    private ItemListingGrpcClient client;

    @BeforeEach
    void setUp() {
        stub = mock(ItemListingServiceGrpc.ItemListingServiceBlockingStub.class);
        client = new ItemListingGrpcClient(stub);
    }

    @Nested
    @DisplayName("addItem")
    class AddItemTests {

        private ItemListingJsonDTO validDto;

        @BeforeEach
        void setUp() {
            validDto = new ItemListingJsonDTO(
                    "Laptop", "A used laptop", 500, Collections.emptyList(), Collections.emptyList(), 1);
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
        }

        @Test
        @DisplayName("adds item with no images")
        void zero_noImages_succeeds() {
            when(stub.addItemListing(any(AddItemListingRequest.class)))
                    .thenReturn(Empty.getDefaultInstance());

            boolean result = client.addItem(validDto);

            assertTrue(result);
        }

        @Test
        @DisplayName("adds a single valid item")
        void one_validItem_returnsTrue() {
            when(stub.addItemListing(any(AddItemListingRequest.class)))
                    .thenReturn(Empty.getDefaultInstance());

            boolean result = client.addItem(validDto);

            assertTrue(result);
        }

        @Test
        @DisplayName("adds multiple items sequentially")
        void many_sequentialAdds_allSucceed() {
            when(stub.addItemListing(any(AddItemListingRequest.class)))
                    .thenReturn(Empty.getDefaultInstance());

            boolean r1 = client.addItem(validDto);
            boolean r2 = client.addItem(
                    new ItemListingJsonDTO(
                            "Phone", "A used phone", 300, Collections.emptyList(), Collections.emptyList(), 2)
            );
            boolean r3 = client.addItem(
                    new ItemListingJsonDTO(
                            "Tablet", "A used tablet", 200, Collections.emptyList(), Collections.emptyList(), 3)
            );

            assertTrue(r1);
            assertTrue(r2);
            assertTrue(r3);
        }

        @Test
        @DisplayName("throws InvalidRequestException on INVALID_ARGUMENT")
        void exceptional_invalidArgument_throwsInvalidRequestException() {
            when(stub.addItemListing(any(AddItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(
                            Status.INVALID_ARGUMENT.withDescription("Price must be positive")));

            InvalidRequestException ex = assertThrows(
                    InvalidRequestException.class,
                    () -> client.addItem(validDto)
            );
            assertEquals("Price must be positive", ex.getMessage());
        }

        @Test
        @DisplayName("throws UpstreamException on INTERNAL error")
        void exceptional_internalError_throwsUpstreamException() {
            when(stub.addItemListing(any(AddItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.INTERNAL));

            assertThrows(
                    UpstreamException.class,
                    () -> client.addItem(validDto)
            );
        }
    }

    @Nested
    @DisplayName("getItemById")
    class GetItemByIdTests {

        private ItemListing validItem;

        @BeforeEach
        void setUp() {
            validItem = ItemListing.newBuilder()
                    .setId(1)
                    .setItemName("Laptop")
                    .setDescription("A used laptop")
                    .setPrice(500)
                    .setOwnerId(1)
                    .build();
        }

        @Test
        @DisplayName("returns empty for non-existent item id")
        void zero_noItem_returnsEmpty() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemListing(any(GetItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.NOT_FOUND));

            var result = client.getItemById(0);

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("returns item when it exists")
        void one_existingItem_returnsItem() {
            ItemListingResponse response = ItemListingResponse.newBuilder()
                    .setItemlisting(validItem)
                    .build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemListing(any(GetItemListingRequest.class)))
                    .thenReturn(response);

            var result = client.getItemById(1);

            assertTrue(result.isPresent());
            assertEquals(1, result.get().getId());
            assertEquals("Laptop", result.get().getItemName());
        }

        @Test
        @DisplayName("returns different items for multiple IDs")
        void many_sequentialGets_returnDifferentItems() {
            ItemListingResponse r1 = ItemListingResponse.newBuilder()
                    .setItemlisting(ItemListing.newBuilder().setId(1).setItemName("Laptop").build())
                    .build();
            ItemListingResponse r2 = ItemListingResponse.newBuilder()
                    .setItemlisting(ItemListing.newBuilder().setId(2).setItemName("Phone").build())
                    .build();
            ItemListingResponse r3 = ItemListingResponse.newBuilder()
                    .setItemlisting(ItemListing.newBuilder().setId(3).setItemName("Tablet").build())
                    .build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemListing(any(GetItemListingRequest.class)))
                    .thenReturn(r1, r2, r3);

            var result1 = client.getItemById(1);
            var result2 = client.getItemById(2);
            var result3 = client.getItemById(3);

            assertTrue(result1.isPresent());
            assertTrue(result2.isPresent());
            assertTrue(result3.isPresent());
            assertEquals("Laptop", result1.get().getItemName());
            assertEquals("Phone", result2.get().getItemName());
            assertEquals("Tablet", result3.get().getItemName());
        }

        @Test
        @DisplayName("returns empty when item not found")
        void boundary_notFound_returnsEmpty() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemListing(any(GetItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.NOT_FOUND));

            var result = client.getItemById(999);

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("throws InvalidRequestException on INVALID_ARGUMENT")
        void exceptional_invalidArgument_throwsInvalidRequestException() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemListing(any(GetItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(
                            Status.INVALID_ARGUMENT.withDescription("Invalid item ID")));

            assertThrows(
                    InvalidRequestException.class,
                    () -> client.getItemById(-1)
            );
        }

        @Test
        @DisplayName("throws UpstreamException on INTERNAL error")
        void exceptional_internal_throwsUpstreamException() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemListing(any(GetItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.INTERNAL));

            assertThrows(
                    UpstreamException.class,
                    () -> client.getItemById(1)
            );
        }
    }

    @Nested
    @DisplayName("getItemsSummaries")
    class GetItemsSummariesTests {

        @Test
        @DisplayName("returns empty list when no items exist")
        void zero_noItems_returnsEmptyList() {
            ListItemSummariesResponse response = ListItemSummariesResponse.newBuilder().build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenReturn(response);

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 0, 0, 1);
            var result = client.getItemsSummaries(criteria);

            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("returns a list with one item")
        void one_singleItem_returnsOne() {
            ListItemSummariesResponse response = ListItemSummariesResponse.newBuilder()
                    .addItems(ItemSummary.newBuilder().setId(1).setItemName("Laptop").setPrice(500).build())
                    .build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenReturn(response);

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 0, 0, 1);
            var result = client.getItemsSummaries(criteria);

            assertNotNull(result);
            assertEquals(1, result.size());
            assertEquals("Laptop", result.get(0).getItemName());
        }

        @Test
        @DisplayName("returns a list with multiple items")
        void many_multipleItems_returnsAll() {
            ListItemSummariesResponse response = ListItemSummariesResponse.newBuilder()
                    .addItems(ItemSummary.newBuilder().setId(1).setItemName("Laptop").build())
                    .addItems(ItemSummary.newBuilder().setId(2).setItemName("Phone").build())
                    .addItems(ItemSummary.newBuilder().setId(3).setItemName("Tablet").build())
                    .build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenReturn(response);

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 0, 0, 1);
            var result = client.getItemsSummaries(criteria);

            assertNotNull(result);
            assertEquals(3, result.size());
        }

        @Test
        @DisplayName("sends filter values from criteria")
        void boundary_filterValues_sentInRequest() {
            ListItemSummariesResponse response = ListItemSummariesResponse.newBuilder().build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenReturn(response);

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 2, 1, 1);
            client.getItemsSummaries(criteria);

            verify(stub).getListItemSummaries(argThat(req ->
                    req.getFilter().getPrice() == 2 && req.getFilter().getDate() == 1));
        }

        @Test
        @DisplayName("throws UpstreamException on INTERNAL error")
        void exceptional_internal_throwsUpstreamException() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.INTERNAL));

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 0, 0, 1);
            assertThrows(
                    UpstreamException.class,
                    () -> client.getItemsSummaries(criteria)
            );
        }
    }

    @Nested
    @DisplayName("getItemsSummaries with ordering")
    class GetItemsSummariesOrderingTests {

        @Test
        @DisplayName("sends no filtering when orderBy values are 0")
        void zero_noFiltering_sendsZero() {
            ListItemSummariesResponse response = ListItemSummariesResponse.newBuilder().build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenReturn(response);

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 0, 0, 1);
            client.getItemsSummaries(criteria);

            verify(stub).getListItemSummaries(argThat(req ->
                    req.getFilter().getPrice() == 0 && req.getFilter().getDate() == 0));
        }

        @Test
        @DisplayName("sends price ordering high to low when orderByPrice is 2")
        void one_orderByPriceHighToLow_sendsTwo() {
            ListItemSummariesResponse response = ListItemSummariesResponse.newBuilder()
                    .addItems(ItemSummary.newBuilder().setId(1).setItemName("Laptop").build())
                    .build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenReturn(response);

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 2, 0, 1);
            var result = client.getItemsSummaries(criteria);

            assertEquals(1, result.size());
            verify(stub).getListItemSummaries(argThat(req -> req.getFilter().getPrice() == 2));
        }

        @Test
        @DisplayName("sends both ordering values correctly")
        void many_bothOrderingValues_sentCorrectly() {
            ListItemSummariesResponse response = ListItemSummariesResponse.newBuilder()
                    .addItems(ItemSummary.newBuilder().setId(1).setItemName("Laptop").build())
                    .addItems(ItemSummary.newBuilder().setId(2).setItemName("Phone").build())
                    .addItems(ItemSummary.newBuilder().setId(3).setItemName("Tablet").build())
                    .build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenReturn(response);

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 1, 2, 1);
            var result = client.getItemsSummaries(criteria);

            assertEquals(3, result.size());
            verify(stub).getListItemSummaries(argThat(req ->
                    req.getFilter().getPrice() == 1 && req.getFilter().getDate() == 2));
        }

        @Test
        @DisplayName("throws UpstreamException on error")
        void exceptional_error_throwsUpstreamException() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getListItemSummaries(any(ListItemListingSummaryRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.INTERNAL));

            ItemSearchCriteriaDTO criteria = new ItemSearchCriteriaDTO("", Collections.emptyList(), 0, 0, 1);
            assertThrows(
                    UpstreamException.class,
                    () -> client.getItemsSummaries(criteria)
            );
        }
    }

    @Nested
    @DisplayName("getThumbnails")
    class GetThumbnailsTests {

        @Test
        @DisplayName("returns empty list for no IDs")
        void zero_emptyIdList_returnsEmpty() {
            GetItemThumbnailsResponse response = GetItemThumbnailsResponse.newBuilder().build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemThumbnails(any(ListItemThumbnailRequest.class)))
                    .thenReturn(response);

            var result = client.getThumbnails(Collections.emptyList());

            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("returns one thumbnail for one ID")
        void one_singleId_returnsOneThumbnail() {
            GetItemThumbnailsResponse response = GetItemThumbnailsResponse.newBuilder()
                    .addThumbnails(ItemThumbnail.newBuilder()
                            .setItemId(1)
                            .setFiletype(ImageFileType.PNG)
                            .setWidth(100)
                            .setHeight(100)
                            .build())
                    .build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemThumbnails(any(ListItemThumbnailRequest.class)))
                    .thenReturn(response);

            var result = client.getThumbnails(List.of(1));

            assertEquals(1, result.size());
            assertEquals(1, result.get(0).getItemId());
        }

        @Test
        @DisplayName("returns thumbnails for multiple IDs")
        void many_multipleIds_returnMultipleThumbnails() {
            GetItemThumbnailsResponse response = GetItemThumbnailsResponse.newBuilder()
                    .addThumbnails(ItemThumbnail.newBuilder().setItemId(1).setFiletype(ImageFileType.PNG).build())
                    .addThumbnails(ItemThumbnail.newBuilder().setItemId(2).setFiletype(ImageFileType.JPG).build())
                    .addThumbnails(ItemThumbnail.newBuilder().setItemId(3).setFiletype(ImageFileType.JPEG).build())
                    .build();

            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemThumbnails(any(ListItemThumbnailRequest.class)))
                    .thenReturn(response);

            var result = client.getThumbnails(List.of(1, 2, 3));

            assertEquals(3, result.size());
        }

        @Test
        @DisplayName("throws UpstreamException on error")
        void exceptional_error_throwsUpstreamException() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.getItemThumbnails(any(ListItemThumbnailRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.INTERNAL));

            assertThrows(
                    UpstreamException.class,
                    () -> client.getThumbnails(List.of(1))
            );
        }
    }

    @Nested
    @DisplayName("removeItem")
    class RemoveItemTests {

        @Test
        @DisplayName("removes item with id 0")
        void boundary_idZero_isForwarded() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.removeItemListing(any(RemoveItemListingRequest.class)))
                    .thenReturn(Empty.getDefaultInstance());

            boolean result = client.removeItem(0);

            assertTrue(result);
            verify(stub).removeItemListing(argThat(request -> request.getItemId() == 0));
        }

        @Test
        @DisplayName("removes an existing item")
        void one_existingItem_returnsTrue() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.removeItemListing(any(RemoveItemListingRequest.class)))
                    .thenReturn(Empty.getDefaultInstance());

            boolean result = client.removeItem(1);

            assertTrue(result);
        }

        @Test
        @DisplayName("removes multiple items sequentially")
        void many_sequentialRemoves_allSucceed() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.removeItemListing(any(RemoveItemListingRequest.class)))
                    .thenReturn(Empty.getDefaultInstance());

            boolean r1 = client.removeItem(1);
            boolean r2 = client.removeItem(2);
            boolean r3 = client.removeItem(3);

            assertTrue(r1);
            assertTrue(r2);
            assertTrue(r3);
        }

        @Test
        @DisplayName("returns false when item not found")
        void boundary_notFound_returnsFalse() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.removeItemListing(any(RemoveItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.NOT_FOUND));

            boolean result = client.removeItem(999);

            assertFalse(result);
        }

        @Test
        @DisplayName("throws InvalidRequestException on INVALID_ARGUMENT")
        void exceptional_invalidArgument_throwsInvalidRequestException() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.removeItemListing(any(RemoveItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(
                            Status.INVALID_ARGUMENT.withDescription("Invalid item ID")));

            assertThrows(
                    InvalidRequestException.class,
                    () -> client.removeItem(-1)
            );
        }

        @Test
        @DisplayName("throws UpstreamException on INTERNAL error")
        void exceptional_internal_throwsUpstreamException() {
            when(stub.withDeadlineAfter(anyLong(), any()))
                    .thenReturn(stub);
            when(stub.removeItemListing(any(RemoveItemListingRequest.class)))
                    .thenThrow(new StatusRuntimeException(Status.INTERNAL));

            assertThrows(
                    UpstreamException.class,
                    () -> client.removeItem(1)
            );
        }
    }
}