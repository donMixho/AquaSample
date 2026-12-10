package com.aldemar.aquasample.backend;

import jakarta.validation.constraints.PositiveOrZero;

public record PhotoMetadataDto(String photoPath, String markerCoordinatesJson, @PositiveOrZero int manualCount) {}
