package com.example.herramientasm2

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.LocalDate

@SpringBootTest
@AutoConfigureMockMvc
class HerramientasM2ApplicationTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Test
    fun registrationAndLoginIssueJwtAndPermissionsAreEnforced() {
        mockMvc.perform(get("/")).andExpect(status().isOk)
        mockMvc.perform(get("/app.js")).andExpect(status().isOk)
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized)

        val registerResponse = mockMvc.perform(
            post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"student@example.com","password":"correct-horse-42"}""")
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString
        val token = Regex(""""accessToken":"([^"]+)"""")
            .find(registerResponse)
            ?.groupValues
            ?.get(1)
            ?: error("Registration response did not contain an access token")

        mockMvc.perform(
            get("/api/auth/me")
                .header("Authorization", "Bearer $token")
        ).andExpect(status().isOk)

        mockMvc.perform(
            get("/api/admin/access-check")
                .header("Authorization", "Bearer $token")
        ).andExpect(status().isForbidden)

        mockMvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"student@example.com","password":"correct-horse-42"}""")
        ).andExpect(status().isOk)

        val accountResponse = mockMvc.perform(
            post("/api/accounts")
                .header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"Cuenta diaria","type":"BANK","currency":"USD","initialBalance":120.00}""")
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString
        val accountId = Regex(""""id":(\d+)""").find(accountResponse)?.groupValues?.get(1)
            ?: error("Account response did not contain an id")

        mockMvc.perform(
            post("/api/transactions")
                .header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{"accountId":$accountId,"type":"INCOME","amount":400.00,"category":"Salario","description":"Ingreso mensual","date":"${LocalDate.now()}"}"""
                )
        ).andExpect(status().isCreated)

        mockMvc.perform(
            post("/api/transactions")
                .header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{"accountId":$accountId,"type":"EXPENSE","amount":35.00,"category":"Comida","description":"Compra","date":"${LocalDate.now()}"}"""
                )
        ).andExpect(status().isCreated)

        val paymentResponse = mockMvc.perform(
            post("/api/payments")
                .header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{"accountId":$accountId,"name":"Servicio de internet","amount":80.00,"dueDate":"${LocalDate.now()}"}"""
                )
        )
            .andExpect(status().isCreated)
            .andReturn()
            .response
            .contentAsString
        val paymentId = Regex(""""id":(\d+)""").find(paymentResponse)?.groupValues?.get(1)
            ?: error("Payment response did not contain an id")

        mockMvc.perform(
            post("/api/payments/$paymentId/pay")
                .header("Authorization", "Bearer $token")
        ).andExpect(status().isOk)

        mockMvc.perform(
            post("/api/payments/$paymentId/pay")
                .header("Authorization", "Bearer $token")
        ).andExpect(status().isConflict)

        mockMvc.perform(
            get("/api/dashboard")
                .header("Authorization", "Bearer $token")
                .param("from", LocalDate.now().toString())
                .param("to", LocalDate.now().toString())
        )
            .andExpect(status().isOk)
            .andExpect(content().string(org.hamcrest.Matchers.containsString("\"balance\":405.00")))

        val cardResponse = mockMvc.perform(
            post("/api/accounts")
                .header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"Tarjeta","type":"CREDIT_CARD","currency":"USD","initialBalance":200.00}""")
        ).andExpect(status().isCreated).andReturn().response.contentAsString
        val cardId = Regex(""""id":(\d+)""").find(cardResponse)?.groupValues?.get(1)
            ?: error("Credit card response did not contain an id")
        mockMvc.perform(
            post("/api/transactions")
                .header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{"accountId":$cardId,"type":"EXPENSE","amount":35.00,"category":"Compras","description":"Compra con tarjeta","date":"${LocalDate.now()}"}"""
                )
        ).andExpect(status().isCreated)
        mockMvc.perform(
            get("/api/accounts")
                .header("Authorization", "Bearer $token")
        )
            .andExpect(status().isOk)
            .andExpect(content().string(org.hamcrest.Matchers.containsString("\"balance\":235.00")))

        val secondUserResponse = mockMvc.perform(
            post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"other@example.com","password":"another-safe-42"}""")
        ).andExpect(status().isCreated).andReturn().response.contentAsString
        val secondUserToken = Regex(""""accessToken":"([^"]+)"""")
            .find(secondUserResponse)?.groupValues?.get(1)
            ?: error("Second registration response did not contain an access token")
        mockMvc.perform(
            post("/api/payments")
                .header("Authorization", "Bearer $secondUserToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """{"accountId":$accountId,"name":"Pago ajeno","amount":10.00,"dueDate":"${LocalDate.now()}"}"""
                )
        ).andExpect(status().isNotFound)
    }
}
