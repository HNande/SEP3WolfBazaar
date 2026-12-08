package dk.via.sep3.entities;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ItemListingEntityTest {

    @Test
    void zero_constructorStartsWithNoPicturesOrCategories() {
        Member owner = member(4);
        ItemListing listing = new ItemListing("Coat", "Warm", 250, owner);

        assertThat(listing.getItemName()).isEqualTo("Coat");
        assertThat(listing.getDescription()).isEqualTo("Warm");
        assertThat(listing.getPrice()).isEqualTo(250);
        assertThat(listing.getOwnerId()).isEqualTo(4);
        assertThat(listing.getOwner()).isSameAs(owner);
        assertThat(listing.getPictures()).isEmpty();
        assertThat(listing.getCategories()).isEmpty();
    }

    @Test
    void one_addPictureLinksBothSides() {
        ItemListing listing = new ItemListing();
        ItemPicture picture = new ItemPicture("a.png", ImageFileType.PNG, "/tmp/a.png");

        listing.addPicture(picture);

        assertThat(listing.getPictures()).containsExactly(picture);
        assertThat(picture.getItemListing()).isSameAs(listing);
    }

    @Test
    void boundary_removePictureUnlinksBothSides() {
        ItemListing listing = new ItemListing();
        ItemPicture picture = new ItemPicture("a.png", ImageFileType.PNG, "/tmp/a.png");
        listing.addPicture(picture);

        listing.removePicture(picture);

        assertThat(listing.getPictures()).isEmpty();
        assertThat(picture.getItemListing()).isNull();
    }

    @Test
    void boundary_onCreateDefaultsListDateToToday() {
        ItemListing listing = new ItemListing();

        listing.onCreate();

        assertThat(listing.getListDate()).isEqualTo(LocalDate.now());
    }

    @Test
    void boundary_onCreateKeepsAnExplicitListDate() {
        ItemListing listing = new ItemListing();
        LocalDate date = LocalDate.of(2024, 5, 6);
        listing.setListDate(date);

        listing.onCreate();

        assertThat(listing.getListDate()).isEqualTo(date);
    }

    private static Member member(int id) {
        Member member = new Member("First", "Last", "user" + id, "pw", "user" + id + "@example.com");
        member.setMemberId(id);
        return member;
    }
}
