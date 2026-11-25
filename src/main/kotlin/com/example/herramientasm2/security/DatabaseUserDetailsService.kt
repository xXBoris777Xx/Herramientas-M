package com.example.herramientasm2.security

import com.example.herramientasm2.user.UserRepository
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.stereotype.Service

@Service
class DatabaseUserDetailsService(
    private val users: UserRepository
) : UserDetailsService {
    override fun loadUserByUsername(username: String): UserDetails {
        val user = users.findByEmailIgnoreCase(username)
            .orElseThrow { UsernameNotFoundException("Usuario o contraseña incorrectos") }

        val authorities = user.roles.flatMap { role ->
            listOf(SimpleGrantedAuthority("ROLE_${role.name}")) +
                role.permissions.map { permission -> SimpleGrantedAuthority(permission.name) }
        }.distinct()

        return User.builder()
            .username(user.email)
            .password(user.passwordHash)
            .authorities(authorities)
            .build()
    }
}
