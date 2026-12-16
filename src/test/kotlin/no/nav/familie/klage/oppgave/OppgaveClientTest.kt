package no.nav.familie.klage.oppgave

import no.nav.familie.klage.behandling.enhet.BarnetrygdEnhet
import no.nav.familie.klage.infrastruktur.exception.ApiFeil
import no.nav.familie.klage.infrastruktur.exception.IntegrasjonException
import no.nav.familie.kontrakter.felles.Ressurs
import no.nav.familie.kontrakter.felles.Tema
import no.nav.familie.kontrakter.felles.jsonMapper
import no.nav.familie.kontrakter.felles.oppgave.FinnMappeResponseDto
import no.nav.familie.kontrakter.felles.oppgave.Oppgave
import no.nav.familie.kontrakter.felles.oppgave.OppgaveResponse
import no.nav.familie.kontrakter.felles.oppgave.Oppgavetype
import no.nav.familie.kontrakter.felles.oppgave.OpprettOppgaveRequest
import no.nav.familie.kontrakter.felles.saksbehandler.Saksbehandler
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import java.net.URI
import java.time.LocalDate
import java.util.UUID
import org.springframework.http.HttpMethod as SpringHttpMethod

class OppgaveClientTest {
    private val baseUrl = URI("http://localhost:8080")
    private val restClientBuilder = RestClient.builder()
    private val mockServer = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val oppgaveClient =
        OppgaveClient(
            restClient = restClientBuilder.build(),
            integrasjonUri = baseUrl,
        )

    @Test
    fun `skal sende alle kall til familie-integrasjoner`() {
        // Arrange
        val oppgaveId = 1L
        val navIdent = "Z999999"
        val oppgave = Oppgave(id = oppgaveId, versjon = 1)
        val oppgaveResponse = jsonMapper.writeValueAsString(Ressurs.success(OppgaveResponse(oppgaveId)))

        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/opprett"))
            .andExpect(method(SpringHttpMethod.POST))
            .andRespond(withSuccess(oppgaveResponse, MediaType.APPLICATION_JSON))
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/$oppgaveId"))
            .andExpect(method(SpringHttpMethod.GET))
            .andRespond(withSuccess(jsonMapper.writeValueAsString(Ressurs.success(oppgave)), MediaType.APPLICATION_JSON))
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/$oppgaveId/ferdigstill"))
            .andExpect(method(SpringHttpMethod.PATCH))
            .andRespond(withSuccess(oppgaveResponse, MediaType.APPLICATION_JSON))
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/$oppgaveId/oppdater"))
            .andExpect(method(SpringHttpMethod.PATCH))
            .andRespond(withSuccess(oppgaveResponse, MediaType.APPLICATION_JSON))
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/fordel"))
            .andExpect(method(SpringHttpMethod.POST))
            .andExpect(content().json("""{"oppgaveId":1,"saksbehandler":"Z999999","versjon":1,"endretAvSaksbehandler":null}"""))
            .andRespond(withSuccess(oppgaveResponse, MediaType.APPLICATION_JSON))
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/mappe/sok?enhetsnr=4489&limit=1000"))
            .andExpect(method(SpringHttpMethod.GET))
            .andRespond(
                withSuccess(
                    jsonMapper.writeValueAsString(Ressurs.success(FinnMappeResponseDto(antallTreffTotalt = 0, mapper = emptyList()))),
                    MediaType.APPLICATION_JSON,
                ),
            )
        mockServer
            .expect(requestTo("$baseUrl/api/saksbehandler"))
            .andExpect(method(SpringHttpMethod.POST))
            .andExpect(content().json("""{"navIdent":"Z999999"}"""))
            .andRespond(
                withSuccess(
                    jsonMapper.writeValueAsString(
                        Ressurs.success(
                            Saksbehandler(
                                navIdent = navIdent,
                                fornavn = "Fornavn",
                                etternavn = "Etternavn",
                                enhet = "4489",
                                enhetsnavn = "Enhet",
                            ),
                        ),
                    ),
                    MediaType.APPLICATION_JSON,
                ),
            )

        // Act
        oppgaveClient.opprettOppgave(
            OpprettOppgaveRequest(
                ident = null,
                saksId = "1",
                tema = Tema.BAR,
                oppgavetype = Oppgavetype.BehandleSak,
                fristFerdigstillelse = LocalDate.now(),
                beskrivelse = "beskrivelse",
                enhetsnummer = "4489",
                behandlingstema = null,
            ),
        )
        oppgaveClient.finnOppgaveMedId(oppgaveId)
        oppgaveClient.ferdigstillOppgave(oppgaveId)
        oppgaveClient.oppdaterOppgave(oppgave)
        oppgaveClient.fordelOppgave(oppgaveId = oppgaveId, saksbehandler = navIdent, versjon = 1)
        oppgaveClient.finnMapper(enhetnummer = "4489", limit = 1000)
        oppgaveClient.hentSaksbehandlerInfo(navIdent)

        // Assert
        mockServer.verify()
    }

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
        val respons = oppgaveClient.hentSaksbehandlerInfo(navIdent)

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
        val feil = assertThrows<RestClientResponseException> { oppgaveClient.hentSaksbehandlerInfo("Z999999") }
        assertThat(feil.statusCode.value()).isEqualTo(status)
        mockServer.verify()
    }

    @ParameterizedTest
    @CsvSource(value = ["Z999999,1", "Z999999,null", "null,1", "null,null"], nullValues = ["null"])
    fun `skal fordele eller nullstille oppgave med versjon i body`(
        saksbehandler: String?,
        versjon: Int?,
    ) {
        // Arrange
        val saksbehandlerJson = saksbehandler?.let { "\"$it\"" } ?: "null"
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/fordel"))
            .andExpect(method(SpringHttpMethod.POST))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("""{"oppgaveId":1,"saksbehandler":$saksbehandlerJson,"versjon":$versjon,"endretAvSaksbehandler":null}"""))
            .andRespond(withSuccess(jsonMapper.writeValueAsString(Ressurs.success(OppgaveResponse(1))), MediaType.APPLICATION_JSON))

        // Act
        val oppgaveId = oppgaveClient.fordelOppgave(oppgaveId = 1, saksbehandler = saksbehandler, versjon = versjon)

        // Assert
        assertThat(oppgaveId).isEqualTo(1L)
        mockServer.verify()
    }

    @Test
    fun `skal håndtere koflikt ved oppgavefordeling`() {
        // Arrange
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/fordel"))
            .andExpect(method(SpringHttpMethod.POST))
            .andExpect(content().json("""{"oppgaveId":1,"saksbehandler":"Z999999","versjon":1}"""))
            .andRespond(withStatus(HttpStatus.CONFLICT))

        // Act & Assert
        val feil = assertThrows<ApiFeil> { oppgaveClient.fordelOppgave(oppgaveId = 1, saksbehandler = "Z999999", versjon = 1) }
        assertThat(feil.httpStatus).isEqualTo(HttpStatus.CONFLICT)
        assertThat(feil.feilmelding).contains("Oppgaven har endret seg")
        mockServer.verify()
    }

    @Test
    fun `skal håndtere allerede ferdigstilt oppgave`() {
        // Arrange
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/fordel"))
            .andExpect(method(SpringHttpMethod.POST))
            .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("Oppgaven allerede er ferdigstilt"))

        // Act & Assert
        val feil = assertThrows<ApiFeil> { oppgaveClient.fordelOppgave(oppgaveId = 1, saksbehandler = "Z999999") }
        assertThat(feil.httpStatus).isEqualTo(HttpStatus.BAD_REQUEST)
        assertThat(feil.feilmelding).contains("er allerede ferdigstilt")
        mockServer.verify()
    }

    @ParameterizedTest
    @ValueSource(ints = [403, 500])
    fun `skal videreformidle andre feil ved oppgavefordeling`(status: Int) {
        // Arrange
        mockServer
            .expect(requestTo("$baseUrl/api/oppgave/fordel"))
            .andExpect(method(SpringHttpMethod.POST))
            .andRespond(withStatus(HttpStatus.valueOf(status)))

        // Act & Assert
        val feil = assertThrows<RestClientResponseException> { oppgaveClient.fordelOppgave(oppgaveId = 1, saksbehandler = "Z999999") }
        assertThat(feil.statusCode.value()).isEqualTo(status)
        mockServer.verify()
    }

    @Nested
    inner class PatchEnhetPåOppgave {
        @Test
        fun `skal patche enhet på oppgave og tilbakestille tilordnet ressurs og mappe`() {
            // Arrange
            val oppgaveId = 1L
            val nyEnhet = BarnetrygdEnhet.OSLO
            val eksisterendeOppgave = Oppgave(id = oppgaveId, versjon = 1)

            mockServer
                .expect(requestTo("$baseUrl/api/oppgave/$oppgaveId"))
                .andExpect(method(SpringHttpMethod.GET))
                .andRespond(
                    withSuccess(
                        jsonMapper.writeValueAsString(Ressurs.success(eksisterendeOppgave)),
                        MediaType.APPLICATION_JSON,
                    ),
                )
            mockServer
                .expect(
                    requestTo("$baseUrl/api/oppgave/$oppgaveId/enhet/${nyEnhet.enhetsnummer}?fjernMappeFraOppgave=true&nullstillTilordnetRessurs=true&versjon=${eksisterendeOppgave.versjon}"),
                ).andExpect(method(SpringHttpMethod.PATCH))
                .andRespond(
                    withSuccess(
                        jsonMapper.writeValueAsString(Ressurs.success(OppgaveResponse(oppgaveId))),
                        MediaType.APPLICATION_JSON,
                    ),
                )

            // Act
            val oppgaveResponse =
                oppgaveClient.patchEnhetPåOppgave(
                    oppgaveId = oppgaveId,
                    nyEnhet = nyEnhet,
                    fjernMappeFraOppgave = true,
                )

            // Assert
            mockServer.verify()
            assertThat(oppgaveResponse.oppgaveId).isEqualTo(oppgaveId)
        }

        @Test
        fun `skal patche enhet på oppgave uten å tilbakestille tilordnet ressurs eller mappe`() {
            // Arrange
            val oppgaveId = 1L
            val nyEnhet = BarnetrygdEnhet.OSLO
            val eksisterendeOppgave = Oppgave(id = oppgaveId, versjon = 1)

            mockServer
                .expect(requestTo("$baseUrl/api/oppgave/$oppgaveId"))
                .andExpect(method(SpringHttpMethod.GET))
                .andRespond(
                    withSuccess(
                        jsonMapper.writeValueAsString(Ressurs.success(eksisterendeOppgave)),
                        MediaType.APPLICATION_JSON,
                    ),
                )
            mockServer
                .expect(
                    requestTo("$baseUrl/api/oppgave/$oppgaveId/enhet/${nyEnhet.enhetsnummer}?fjernMappeFraOppgave=false&nullstillTilordnetRessurs=false&versjon=${eksisterendeOppgave.versjon}"),
                ).andExpect(method(SpringHttpMethod.PATCH))
                .andRespond(
                    withSuccess(
                        jsonMapper.writeValueAsString(Ressurs.success(OppgaveResponse(oppgaveId))),
                        MediaType.APPLICATION_JSON,
                    ),
                )

            // Act
            val oppgaveResponse =
                oppgaveClient.patchEnhetPåOppgave(
                    oppgaveId = oppgaveId,
                    nyEnhet = nyEnhet,
                    fjernMappeFraOppgave = false,
                    nullstillTilordnetRessurs = false,
                )

            // Assert
            mockServer.verify()
            assertThat(oppgaveResponse.oppgaveId).isEqualTo(oppgaveId)
        }

        @Test
        fun `skal håndtere feil ved patching an enhet på oppgave`() {
            // Arrange
            val oppgaveId = 1L
            val nyEnhet = BarnetrygdEnhet.OSLO
            val eksisterendeOppgave = Oppgave(id = oppgaveId, versjon = 1)

            mockServer
                .expect(requestTo("$baseUrl/api/oppgave/$oppgaveId"))
                .andExpect(method(SpringHttpMethod.GET))
                .andRespond(
                    withSuccess(
                        jsonMapper.writeValueAsString(Ressurs.success(eksisterendeOppgave)),
                        MediaType.APPLICATION_JSON,
                    ),
                )
            mockServer
                .expect(
                    requestTo("$baseUrl/api/oppgave/$oppgaveId/enhet/${nyEnhet.enhetsnummer}?fjernMappeFraOppgave=false&nullstillTilordnetRessurs=true&versjon=${eksisterendeOppgave.versjon}"),
                ).andExpect(method(SpringHttpMethod.PATCH))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST))

            // Act & assert
            val exception =
                assertThrows<IntegrasjonException> {
                    oppgaveClient.patchEnhetPåOppgave(
                        oppgaveId = oppgaveId,
                        nyEnhet = nyEnhet,
                        fjernMappeFraOppgave = false,
                    )
                }
            assertThat(exception.message).isEqualTo("Oppdatering av enhet på oppgave feilet.")
            mockServer.verify()
        }
    }
}
