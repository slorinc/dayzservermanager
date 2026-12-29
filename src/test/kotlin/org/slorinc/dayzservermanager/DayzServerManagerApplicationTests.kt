package org.slorinc.dayzservermanager

import org.junit.jupiter.api.Test
import org.slorinc.dayzservermanager.services.BattleyeRconClient
import org.slorinc.dayzservermanager.services.RconUnavailableException
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.mockito.Mockito

@SpringBootTest(
    properties = [
        "app.discord.api-url=https://discord.test/api/v10",
        "app.discord.bot-token=test-token",
        "app.discord.channel-id=test-channel",
        "app.rcon.host=127.0.0.1",
        "app.rcon.port=2305",
        "app.rcon.password=test-password"
    ]
)
@AutoConfigureMockMvc
class DayzServerManagerApplicationTests {

    @Autowired
    lateinit var mockMvc: MockMvc

    @MockitoBean
    lateinit var battleyeRconClient: BattleyeRconClient

    @Test
    fun contextLoads() {
    }

    @Test
    fun getPlayerCountReturnsJson() {
        Mockito.`when`(battleyeRconClient.getPlayerCount()).thenReturn(12)

        mockMvc.perform(get("/rcon"))
            .andExpect(status().isOk)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().string("12"))
    }

    @Test
    fun rconFailuresReturnBadGateway() {
        Mockito.`when`(battleyeRconClient.getPlayerCount())
            .thenThrow(RconUnavailableException("RCON server did not respond"))

        mockMvc.perform(get("/rcon"))
            .andExpect(status().isBadGateway)
            .andExpect(content().json("""{"error":"RCON server did not respond"}"""))
    }
}
