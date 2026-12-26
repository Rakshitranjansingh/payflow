package com.rakshit.payflow.api;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
class PaymentControllerTest {
    @Autowired MockMvc mvc;
    private static final String BODY = """
        {"customerId":"cust-1","subscriptionId":"sub-1","amount":499.00,"currency":"INR"}""";
    @Test void createThenReplayReturnsSamePayment() throws Exception {
        String first = mvc.perform(post("/payments").header("X-Api-Key","test-key")
                .header("Idempotency-Key","key-1").contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("CREATED"))
            .andReturn().getResponse().getContentAsString();
        String second = mvc.perform(post("/payments").header("X-Api-Key","test-key")
                .header("Idempotency-Key","key-1").contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertEquals(first, second);
    }
    @Test void sameKeyDifferentPayloadIs409() throws Exception {
        mvc.perform(post("/payments").header("X-Api-Key","test-key").header("Idempotency-Key","key-2")
            .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isAccepted());
        mvc.perform(post("/payments").header("X-Api-Key","test-key").header("Idempotency-Key","key-2")
            .contentType(MediaType.APPLICATION_JSON)
            .content(BODY.replace("499.00","999.00"))).andExpect(status().isConflict());
    }
    @Test void missingApiKeyIs401() throws Exception {
        mvc.perform(post("/payments").header("Idempotency-Key","key-3")
            .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isUnauthorized());
    }
    @Test void invalidAmountIs400() throws Exception {
        mvc.perform(post("/payments").header("X-Api-Key","test-key").header("Idempotency-Key","key-4")
            .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("499.00","-5")))
            .andExpect(status().isBadRequest());
    }
}
