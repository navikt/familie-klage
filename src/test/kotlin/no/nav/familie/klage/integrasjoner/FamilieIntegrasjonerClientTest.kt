package no.nav.familie.klage.integrasjoner

import no.nav.familie.kontrakter.felles.Fagsystem
import no.nav.familie.kontrakter.felles.Ressurs
import no.nav.familie.kontrakter.felles.dokdist.Distribusjonstype
import no.nav.familie.kontrakter.felles.jsonMapper
import no.nav.familie.kontrakter.felles.organisasjon.Organisasjon
import no.nav.familie.kontrakter.felles.saksbehandler.Saksbehandler
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withServerError
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import java.net.URI
import org.springframework.http.HttpMethod as SpringHttpMethod

class FamilieIntegrasjonerClientTest {
    private val restClientBuilder = RestClient.builder()
    private val mockServer = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val baseUrl = "http://localhost:8080"

    private val client =
        FamilieIntegrasjonerClient(
            restClient = restClientBuilder.build(),
            integrasjonUri = URI.create(baseUrl),
        )

    @ParameterizedTest
    @ValueSource(strings = ["Z999999", "VL"])
    fun `skal hente saksbehandler med ident i body`(navIdent: String) {
        // Arrange
        val saksbehandler = Saksbehandler(navIdent, "Test", "Saksbehandler", "4489")
        mockServer
            .expect(requestTo("$baseUrl/api/saksbehandler"))
            .andExpect(method(SpringHttpMethod.POST))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("""{"navIdent":"$navIdent"}"""))
            .andRespond(withSuccess(jsonMapper.writeValueAsString(Ressurs.success(saksbehandler)), MediaType.APPLICATION_JSON))

        // Act
        val respons = client.hentSaksbehandlerInfo(navIdent)

        // Assert
        assertThat(respons.navIdent).isEqualTo(navIdent)
        assertThat(respons.fornavn).isEqualTo("Test")
        assertThat(respons.etternavn).isEqualTo("Saksbehandler")
        assertThat(respons.enhet).isEqualTo("4489")
        mockServer.verify()
    }

    @ParameterizedTest
    @ValueSource(ints = [403, 500])
    fun `skal videreformidle feil fra saksbehandleroppslag`(status: Int) {
        // Arrange
        mockServer
            .expect(requestTo("$baseUrl/api/saksbehandler"))
            .andExpect(method(SpringHttpMethod.POST))
            .andRespond(withStatus(HttpStatus.valueOf(status)))

        // Act & Assert
        val feil = assertThrows<RestClientResponseException> { client.hentSaksbehandlerInfo("Z999999") }
        assertThat(feil.statusCode.value()).isEqualTo(status)
        mockServer.verify()
    }

    @Test
    fun `skal distribuere brev med begge distribuerBrev-varianter`() {
        repeat(2) {
            mockServer
                .expect(requestTo("$baseUrl/api/dist/v1"))
                .andExpect(method(SpringHttpMethod.POST))
                .andRespond(withSuccess(jsonMapper.writeValueAsString(Ressurs.success("123")), MediaType.APPLICATION_JSON))
        }

        assertThat(client.distribuerBrev("1234", Distribusjonstype.VEDTAK)).isEqualTo("123")
        assertThat(client.distribuerBrev("1234", Distribusjonstype.VEDTAK, null, Fagsystem.BA)).isEqualTo("123")

        mockServer.verify()
    }

    @Test
    fun `skal hente dokument i arkivformat`() {
        mockServer
            .expect(requestTo("$baseUrl/api/journalpost/hentdokument/1234/5678?variantFormat=ARKIV"))
            .andExpect(method(SpringHttpMethod.GET))
            .andRespond(withSuccess(jsonMapper.writeValueAsString(Ressurs.success(byteArrayOf(1, 2))), MediaType.APPLICATION_JSON))

        assertThat(client.hentDokument("1234", "5678")).containsExactly(1, 2)

        mockServer.verify()
    }

    @Test
    fun `skal videreformidle serverfeil ved henting av journalpost`() {
        mockServer
            .expect(requestTo("$baseUrl/api/journalpost?journalpostId=1234"))
            .andRespond(withServerError())

        assertThrows<HttpServerErrorException> { client.hentJournalpost("1234") }

        mockServer.verify()
    }

    @Test
    fun `skal hente url til A-inntekt`() {
        mockServer
            .expect(requestTo("$baseUrl/api/arbeid-og-inntekt/hent-url"))
            .andExpect(method(SpringHttpMethod.POST))
            .andExpect(content().json("""{"ident":"12345678910"}"""))
            .andRespond(withSuccess(jsonMapper.writeValueAsString(Ressurs.success("https://a-inntekt")), MediaType.APPLICATION_JSON))

        assertThat(client.hentAInntektUrl("12345678910")).isEqualTo("https://a-inntekt")

        mockServer.verify()
    }

    @Nested
    inner class HentOrganisasjon {
        @Test
        fun `skal hente organisasjon`() {
            // Arrange
            val orgNummer = "123456789"
            val uri = "$baseUrl/api/organisasjon/$orgNummer"

            mockServer
                .expect(requestTo(uri))
                .andExpect(method(SpringHttpMethod.GET))
                .andRespond(
                    withSuccess(
                        jsonMapper.writeValueAsString(
                            Ressurs.success(Organisasjon(navn = "navn", organisasjonsnummer = orgNummer)),
                        ),
                        MediaType.APPLICATION_JSON,
                    ),
                )

            // Act
            val organisasjon = client.hentOrganisasjon(orgNummer = orgNummer)

            // Assert
            mockServer.verify()
            assertThat(organisasjon.organisasjonsnummer).isEqualTo(orgNummer)
            assertThat(organisasjon.navn).isEqualTo("navn")
            assertThat(organisasjon.adresse).isNull()
        }

        @Test
        fun `skal kaste feil om ressurs er failure`() {
            // Arrange
            val orgNummer = "123456789"
            val uri = "$baseUrl/api/organisasjon/$orgNummer"

            mockServer
                .expect(requestTo(uri))
                .andExpect(method(SpringHttpMethod.GET))
                .andRespond(
                    withSuccess(
                        jsonMapper.writeValueAsString(Ressurs.failure<Organisasjon>(errorMessage = "Ops! En ukjent feil oppstod.")),
                        MediaType.APPLICATION_JSON,
                    ),
                )

            // Act & assert
            val exception = assertThrows<IllegalStateException> { client.hentOrganisasjon(orgNummer = orgNummer) }
            assertThat(exception.message).isEqualTo("Ops! En ukjent feil oppstod.")
        }
    }
}
