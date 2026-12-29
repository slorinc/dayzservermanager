package org.slorinc.dayzservermanager.controllers

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import org.slorinc.dayzservermanager.services.BattleyeRconClient
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.CrossOrigin
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@CrossOrigin
@RequestMapping("/rcon")
class RConController(val battlEyeRconClient: BattleyeRconClient) {

    @GetMapping(produces = [MediaType.APPLICATION_JSON_VALUE])
    @Operation(summary = "Get player count")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "OK"),
            ApiResponse(responseCode = "502", description = "RCON request failed")]
    )
    fun getPlayerCount(): ResponseEntity<Int> {
        return ResponseEntity.ok().body(battlEyeRconClient.getPlayerCount())
    }
}