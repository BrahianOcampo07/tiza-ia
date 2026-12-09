package com.tizaia.cifrado;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

@Component
@Converter
public class ConvertidorCifrado implements AttributeConverter<String, String> {
    private final CifradorDeTexto cifrador;

    public ConvertidorCifrado(CifradorDeTexto cifrador) {
        this.cifrador = cifrador;
    }

    @Override
    public String convertToDatabaseColumn(String atributo) {
        return cifrador.cifrar(atributo);
    }

    @Override
    public String convertToEntityAttribute(String columna) {
        return cifrador.descifrar(columna);
    }
}
