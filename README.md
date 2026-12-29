# DayZ Server Manager

Manage a DayZ dedicated server through BattlEye RCON, expose the player count over HTTP, and update a Discord channel with the current count.

## Requirements

* Java 17 or newer
* A BattlEye RCON-enabled DayZ server
* A Discord bot token and channel ID

## Configuration

Provide configuration through environment variables before starting the application:

| Variable | Required | Description |
| --- | --- | --- |
| `RCON_HOST` | Yes | Address of the DayZ server |
| `RCON_PASSWORD` | Yes | BattlEye RCON password |
| `RCON_PORT` | No | BattlEye RCON port; defaults to `2305` |
| `DISCORD_BOT_TOKEN` | Yes | Discord bot token |
| `DISCORD_CHANNEL_ID` | Yes | Channel whose name will be updated |
| `DISCORD_API_URL` | No | Discord API base URL; defaults to `https://discord.com/api/v10` |

Do not commit credentials. Rotate any RCON password previously used with this repository.

## Run

Start the application with:

```sh
./gradlew :bootRun
```

Build and run the tests with:

```sh
./gradlew clean build
```

## HTTP API

`GET /rcon` returns the current player count as a JSON number. This endpoint is intentionally unauthenticated and CORS-enabled; restrict access at the network or reverse-proxy layer if it should not be publicly reachable.

The interactive API documentation is available at <http://localhost:8080/swagger-ui/index.html>.

## Resources

* [BattlEye RCON protocol description](https://www.battleye.com/downloads/BERConProtocol.txt)
