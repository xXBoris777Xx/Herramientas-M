package com.example.herramientasm2.auth

import com.example.herramientasm2.user.RoleRepository
import com.example.herramientasm2.user.UserEntity
import com.example.herramientasm2.user.UserRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit

@Service
class AuthService(
    private val users: UserRepository,
    private val roles: RoleRepository,
    private val passwordEncoder: PasswordEncoder,
    private val authenticationManager: AuthenticationManager,
    private val jwtEncoder: JwtEncoder,
    @Value("\${app.jwt.issuer}") issuer: String,
    @Value("\${app.jwt.expiration-minutes}") expirationMinutes: Long
) {
    private val issuer = issuer
    private val expirationMinutes = expirationMinutes

    @Transactional
    fun register(request: RegisterRequest): TokenResponse {
        val email = request.email.trim().lowercase()
        if (request.password.toByteArray(Charsets.UTF_8).size > 72) {
            throw PasswordTooLongException()
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw EmailAlreadyRegisteredException()
        }
        val userRole = roles.findByName("USER")
            .orElseThrow { IllegalStateException("No se encontró el rol USER en la base de datos") }
        val user = users.save(
            UserEntity(
                email = email,
                passwordHash = requireNotNull(passwordEncoder.encode(request.password)),
                roles = mutableSetOf(userRole)
            )
        )
        return createToken(user.email, authoritiesFor(user))
    }

    fun login(request: LoginRequest): TokenResponse {
        val authentication = authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(
                request.email.trim().lowercase(),
                request.password
            )
        )
        return createToken(
            authentication.name,
            authentication.authorities.map { requireNotNull(it.authority) }
        )
    }

    private fun authoritiesFor(user: UserEntity): List<String> =
        user.roles.flatMap { role ->
            listOf("ROLE_${role.name}") + role.permissions.map { it.name }
        }.distinct()

    private fun createToken(subject: String, authorities: List<String>): TokenResponse {
        val now = Instant.now()
        val expiresAt = now.plus(expirationMinutes, ChronoUnit.MINUTES)
        val claims = JwtClaimsSet.builder()
            .issuer(issuer)
            .issuedAt(now)
            .expiresAt(expiresAt)
            .subject(subject)
            .claim("authorities", authorities)
            .build()
        val token = jwtEncoder.encode(
            JwtEncoderParameters.from(
                org.springframework.security.oauth2.jwt.JwsHeader.with(MacAlgorithm.HS256).build(),
                claims
            )
        ).tokenValue
        return TokenResponse(token, expiresIn = ChronoUnit.SECONDS.between(now, expiresAt))
    }
}

class EmailAlreadyRegisteredException : RuntimeException()
class PasswordTooLongException : RuntimeException()
