package com.rentora.agreement;

/** A numbered piece of the agreement. {@code ordinal} is what citations refer to ([C1], [C2]...). */
public record Clause(int ordinal, String label, int page, String text) {}
