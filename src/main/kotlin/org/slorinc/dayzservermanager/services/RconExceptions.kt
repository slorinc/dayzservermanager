package org.slorinc.dayzservermanager.services

open class RconException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class RconProtocolException(message: String) : RconException(message)

class RconAuthenticationException : RconException("RCON authentication failed")

class RconUnavailableException(message: String, cause: Throwable? = null) : RconException(message, cause)
