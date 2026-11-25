package com.example.herramientasm2.user

import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/admin")
class UserManagementController {
    @GetMapping("/access-check")
    @PreAuthorize("hasAuthority('USER:MANAGE')")
    fun accessCheck(): Map<String, String> = mapOf("message" to "Acceso administrativo autorizado")
}
