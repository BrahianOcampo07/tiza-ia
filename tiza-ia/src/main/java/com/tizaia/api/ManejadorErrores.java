package com.tizaia.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(annotations = RestController.class)
public class ManejadorErrores {
    @ExceptionHandler(ExcepcionApi.class)
    public ResponseEntity<ErrorApi> alFallar(ExcepcionApi e) {
        return ResponseEntity.status(e.estado()).body(ErrorApi.de(e.codigo(), e.getMessage(), e.idConversacion()));
    }

    /** Un identificador mal formado en la ruta equivale a un recurso inexistente (sin pistas para quien sondea). */
    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorApi> alFallarElIdentificador(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("NO_ENCONTRADO", "No encontramos el recurso solicitado."));
    }

    /** Una restricción de la base (por ejemplo, una suscripción activa duplicada por peticiones simultáneas). */
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ErrorApi> alViolarIntegridad(org.springframework.dao.DataIntegrityViolationException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de("CONFLICTO", "La operación entra en conflicto con el estado actual. Recarga e intenta de nuevo."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorApi> alLeerCuerpoInvalido(HttpMessageNotReadableException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorApi.de("SOLICITUD_INVALIDA", "La solicitud no tiene el formato esperado."));
    }
}
