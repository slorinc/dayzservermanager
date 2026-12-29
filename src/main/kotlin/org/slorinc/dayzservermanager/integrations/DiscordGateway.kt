package org.slorinc.dayzservermanager.integrations

import org.apache.logging.log4j.kotlin.Logging
import org.slorinc.dayzservermanager.configurations.properties.DiscordProperties
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import java.net.http.HttpClient
import java.time.Duration

@Service
class DiscordGateway(val discordProperties: DiscordProperties, val restClientBuilder: RestClient.Builder) : Logging {

    private val restClient = restClientBuilder
        .requestFactory(
            JdkClientHttpRequestFactory(
                HttpClient.newBuilder()
                    .connectTimeout(CONNECT_TIMEOUT)
                    .build()
            ).apply {
                setReadTimeout(READ_TIMEOUT)
            }
        )
        .build()

    fun updatePlayerCount(playerCount: Int) {
        val discordChannelUpdateRequest = DiscordChannelUpdateRequest("Namalsk: $playerCount")

        restClient.patch()
            .uri("${discordProperties.apiUrl}/channels/{channelId}", discordProperties.channelId)
            .header(HttpHeaders.AUTHORIZATION, "Bot ${discordProperties.botToken}")
            .contentType(MediaType.APPLICATION_JSON)
            .body(discordChannelUpdateRequest)
            .retrieve()
            .toEntity(DiscordChannelUpdateResponse::class.java)

        logger.debug("Discord Modify Channel call successful")
    }


}

data class DiscordChannelUpdateResponse(val id: String)

data class DiscordChannelUpdateRequest(val name: String)

private val CONNECT_TIMEOUT = Duration.ofSeconds(5)
private val READ_TIMEOUT = Duration.ofSeconds(10)
