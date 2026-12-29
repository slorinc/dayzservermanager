package org.slorinc.dayzservermanager.controllers

import org.slorinc.dayzservermanager.services.RconException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(RconException::class)
    fun handleRconException(exception: RconException): ResponseEntity<ApiError> =
        ResponseEntity.status(HttpStatus.BAD_GATEWAY)
            .body(ApiError(exception.message ?: "RCON request failed"))
}

data class ApiError(val error: String)
