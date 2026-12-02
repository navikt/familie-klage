package no.nav.familie.klage.personopplysninger

import no.nav.familie.klage.felles.dto.EgenAnsattResponse
import no.nav.familie.kontrakter.felles.Ressurs
import no.nav.familie.kontrakter.felles.jsonMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.net.URI
import org.springframework.http.HttpMethod as SpringHttpMethod

class PersonopplysningerIntegrasjonerClientTest {
    private val baseUrl = URI("http://localhost:8080")
    private val restClientBuilder = RestClient.builder()
    private val mockServer = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val client =
        PersonopplysningerIntegrasjonerClient(
            restClient = restClientBuilder.build(),
            integrasjonUri = baseUrl,
        )

    @Test
    fun `skal sjekke egen ansatt mot familie-integrasjoner`() {
        // Arrange
        mockServer
            .expect(requestTo("$baseUrl/api/egenansatt"))
            .andExpect(method(SpringHttpMethod.POST))
            .andRespond(
                withSuccess(
                    jsonMapper.writeValueAsString(Ressurs.success(EgenAnsattResponse(erEgenAnsatt = true))),
                    MediaType.APPLICATION_JSON,
                ),
            )

        // Act
        val erEgenAnsatt = client.egenAnsatt("12345678910")

        // Assert
        assertThat(erEgenAnsatt).isTrue()
        mockServer.verify()
    }
}
