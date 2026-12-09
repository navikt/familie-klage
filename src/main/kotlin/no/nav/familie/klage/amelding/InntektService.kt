package no.nav.familie.klage.amelding

import no.nav.familie.klage.fagsak.FagsakService
import no.nav.familie.klage.integrasjoner.FamilieIntegrasjonerClient
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class InntektService(
    private val familieIntegrasjonerClient: FamilieIntegrasjonerClient,
    private val fagsakService: FagsakService,
) {
    fun genererAInntektUrlPåFagsak(fagsakId: UUID): String {
        val fagsak = fagsakService.hentFagsak(fagsakId)
        return familieIntegrasjonerClient.hentAInntektUrl(fagsak.hentFagsakEierIdent())
    }
}
