package com.rentora.property;

/** The editable, agreed-upon description of a property. Values are already validated and trimmed. */
public record PropertyDetails(
        String nickname,
        String addressLine1,
        String addressLine2,
        String locality,
        String city,
        String state,
        String pincode,
        PropertyType propertyType) {}
