package com.learning.carelink.common.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@Converter
@RequiredArgsConstructor
public class RegistrationNumberConverter implements AttributeConverter<String,String> {
    private final DataCipher cipher;
    @Override public String convertToDatabaseColumn(String value) { return cipher.encrypt(value,"doctor-registration"); }
    @Override public String convertToEntityAttribute(String value) { return cipher.decrypt(value,"doctor-registration"); }
}
