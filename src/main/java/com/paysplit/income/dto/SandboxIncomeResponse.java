package com.paysplit.income.dto;

/** duplicate = true means this (source, externalReference) was already received; nothing new was created. */
public record SandboxIncomeResponse(boolean duplicate, IncomeEventResponse incomeEvent) {
}
