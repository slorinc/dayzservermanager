package org.slorinc.dayzservermanager.configurations.properties

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.rcon")
data class RconProperties(
    val host: String,
    val port: Int,
    val password: String
)