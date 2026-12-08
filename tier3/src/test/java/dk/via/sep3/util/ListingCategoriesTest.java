package dk.via.sep3.util;

import dk.via.sep3.generated.Category;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ListingCategoriesTest {

    @Test
    void many_supportedNamesExcludeSentinelsAndTheOutdoorGoodsAlias() {
        List<String> names = ListingCategories.supportedNames();

        assertThat(names)
                .contains("CLOTHING", "GARDENING", "CURIOSITIES", "PET_SUPPLIES")
                .doesNotContain("UNSPECIFIED", "UNRECOGNIZED", "OUTDOOR_GOODS")
                .doesNotHaveDuplicates();
    }

    @Test
    void many_namesCollapseAliasesAndRemoveDuplicates() {
        List<String> names = ListingCategories.names(
                List.of(Category.CLOTHING, Category.OUTDOOR_GOODS, Category.GARDENING, Category.CLOTHING));

        assertThat(names).containsExactly("CLOTHING", "GARDENING");
    }

    @Test
    void interface_namesRejectUnspecifiedCategory() {
        assertThatThrownBy(() -> ListingCategories.names(List.of(Category.UNSPECIFIED)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void interface_namesRejectUnrecognizedCategory() {
        assertThatThrownBy(() -> ListingCategories.names(List.of(Category.UNRECOGNIZED)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void many_searchNamesIncludeLegacyStoredNames() {
        assertThat(ListingCategories.searchNames(List.of(Category.OUTDOOR_GOODS)))
                .containsExactly("GARDENING", "OUTDOOR_GOODS");
        assertThat(ListingCategories.searchNames(List.of(Category.CURIOSITIES)))
                .containsExactly("CURIOSITIES", "CURIOS");
        assertThat(ListingCategories.searchNames(List.of(Category.CLOTHING)))
                .containsExactly("CLOTHING");
    }

    @Test
    void zero_searchNamesOfEmptyListIsEmpty() {
        assertThat(ListingCategories.searchNames(List.of())).isEmpty();
    }

    @Test
    void boundary_fromStoredNameMapsOutdoorGoodsAlias() {
        assertThat(ListingCategories.fromStoredName("OUTDOOR_GOODS")).isEqualTo(Category.GARDENING);
    }

    @Test
    void boundary_fromStoredNameMapsCuriosAlias() {
        assertThat(ListingCategories.fromStoredName("CURIOS")).isEqualTo(Category.CURIOSITIES);
    }

    @Test
    void one_fromStoredNameIgnoresSurroundingWhitespace() {
        assertThat(ListingCategories.fromStoredName(" electronics ")).isEqualTo(Category.ELECTRONICS);
    }

    @Test
    void boundary_fromStoredNameReturnsUnspecifiedForUnknownName() {
        assertThat(ListingCategories.fromStoredName("SPACESHIPS")).isEqualTo(Category.UNSPECIFIED);
    }

    @Test
    void interface_fromStoredNameReturnsUnspecifiedForUnrecognizedName() {
        assertThat(ListingCategories.fromStoredName("UNRECOGNIZED")).isEqualTo(Category.UNSPECIFIED);
    }
}
