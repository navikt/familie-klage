package no.nav.familie.klage.personopplysninger

import no.nav.familie.klage.felles.dto.EgenAnsattRequest
import no.nav.familie.klage.felles.dto.EgenAnsattResponse
import no.nav.familie.kontrakter.felles.Ressurs
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import java.net.URI

@Component
class PersonopplysningerIntegrasjonerClient(
    @Qualifier("integrasjonerRestClient") private val restClient: RestClient,
    @Value("\${FAMILIE_INTEGRASJONER_URL}") private val integrasjonUri: URI,
) {
    fun egenAnsatt(ident: String): Boolean =
        restClient
            .post()
            .uri(URI.create("$integrasjonUri/api/egenansatt"))
            .contentType(MediaType.APPLICATION_JSON)
            .body(EgenAnsattRequest(ident))
            .retrieve()
            .body<Ressurs<EgenAnsattResponse>>()!!
            .data!!
            .erEgenAnsatt
}
