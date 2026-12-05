package com.transport;

import com.transport.exception.BadRequestException;
import com.transport.util.GeometryUtils;
import com.transport.validation.IndianMobileValidator;
import com.transport.validation.IndianRegistrationValidator;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.MultiLineString;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IndianValidatorsAndGeometryTest {

    @Test
    void shouldNormalizeValidIndianMobileNumbers() {
        assertThat(IndianMobileValidator.normalizeAndValidate("9876543210")).isEqualTo("+919876543210");
        assertThat(IndianMobileValidator.normalizeAndValidate("+91 98765-43210")).isEqualTo("+919876543210");
        assertThat(IndianMobileValidator.normalizeAndValidate("09876543210")).isEqualTo("+919876543210");
    }

    @Test
    void shouldRejectInvalidMobileNumbers() {
        assertThatThrownBy(() -> IndianMobileValidator.normalizeAndValidate("1234567890"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> IndianMobileValidator.normalizeAndValidate("98765"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void shouldNormalizeAndValidateIndianVehicleRegistrations() {
        assertThat(IndianRegistrationValidator.normalizeAndValidate("mp 09 ab 1234")).isEqualTo("MP09AB1234");
        assertThat(IndianRegistrationValidator.normalizeAndValidate("22-BH-1234-AB")).isEqualTo("22BH1234AB");
        assertThatThrownBy(() -> IndianRegistrationValidator.normalizeAndValidate("INVALID-123"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void shouldExtractOrderedLineCoordinatesFromLineStringAndMultiLineString() {
        LineString ls = GeometryUtils.createLineStringFromLonLat(List.of(
                List.of(75.8577, 22.7196),
                List.of(75.9500, 22.8500)
        ));
        assertThat(GeometryUtils.extractOrderedLineCoordinates(ls)).hasSize(1);
        assertThat(GeometryUtils.haversineMeters(22.7196, 75.8577, 22.8500, 75.9500)).isGreaterThan(15000.0);

        MultiLineString mls = GeometryUtils.createMultiLineStringFromLonLat(List.of(
                List.of(List.of(75.8577, 22.7196), List.of(75.90, 22.80)),
                List.of(List.of(75.90, 22.80), List.of(75.7849, 23.1765))
        ));
        assertThat(GeometryUtils.extractOrderedLineCoordinates(mls)).hasSize(2);
        assertThat(GeometryUtils.flattenOrderedVertices(mls)).hasSize(3);

        var pt = GeometryUtils.createPoint(22.7196, 91.7362);
        var swapped = GeometryUtils.swapXY(pt);
        assertThat(swapped.getX()).isEqualTo(22.7196);
        assertThat(swapped.getY()).isEqualTo(91.7362);
        assertThat(swapped.getSRID()).isEqualTo(4326);
        assertThat(GeometryUtils.buildBoundingBoxWkt(22.7196, 75.8577, 600.0)).startsWith("POLYGON((");
    }
}
