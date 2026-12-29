package org.slorinc.dayzservermanager.configurations.properties

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.discord")
data class DiscordProperties(
    val apiUrl: String,
    val channelId: String,
    val botToken: String
)
