package com.dto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// Reads the old DEBIT and CREDIT values as CURRENT and CREDIT_CARD, so existing accounts still load.
@Converter
public class BankAccountTypeConverter implements AttributeConverter<BankAccountType, String> {

    @Override
    public String convertToDatabaseColumn(BankAccountType type) {
        return type == null ? null : type.name();
    }

    @Override
    public BankAccountType convertToEntityAttribute(String value) {
        return BankAccountType.fromStored(value);
    }
}
