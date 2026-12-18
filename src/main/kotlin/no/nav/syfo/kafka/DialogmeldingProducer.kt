package no.nav.syfo.kafka

import no.nav.helse.eiFellesformat2.XMLEIFellesformat
import no.nav.helse.msgHead.XMLMsgHead
import no.nav.syfo.model.*
import no.nav.syfo.util.*
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.slf4j.LoggerFactory
import java.io.*
import javax.xml.bind.Marshaller

class DialogmeldingProducer(
    private val kafkaProducerDialogmelding: KafkaProducer<String, DialogmeldingForKafka>,
) {
    fun sendDialogmelding(
        receivedDialogmelding: ReceivedDialogmelding,
        avsenderBehandler: Behandler?,
        journalpostId: String,
        antallVedlegg: Int,
    ) {
        try {
            val dialogmeldingForKafka = createDialogmeldingForKafka(
                receivedDialogmelding = receivedDialogmelding,
                avsenderBehandler = avsenderBehandler,
                journalpostId = journalpostId,
                antallVedlegg = antallVedlegg,
            )
            kafkaProducerDialogmelding.send(
                ProducerRecord(
                    DIALOGMELDING_TOPIC,
                    dialogmeldingForKafka.msgId,
                    dialogmeldingForKafka,
                )
            ).also { it.get() }
        } catch (e: Exception) {
            log.error(
                "Exception was thrown when attempting to send dialogmelding with id {}: ${e.message}",
                receivedDialogmelding.msgId,
                e
            )
            throw e
        }
    }

    fun createDialogmeldingForKafka(
        receivedDialogmelding: ReceivedDialogmelding,
        avsenderBehandler: Behandler?,
        journalpostId: String,
        antallVedlegg: Int,
    ): DialogmeldingForKafka {
        return DialogmeldingForKafka(
            msgId = receivedDialogmelding.msgId,
            msgType = receivedDialogmelding.msgType.toKafkaMsgType(),
            navLogId = receivedDialogmelding.navLogId,
            mottattTidspunkt = receivedDialogmelding.mottattDato,
            conversationRef = receivedDialogmelding.conversationRef,
            parentRef = receivedDialogmelding.parentRef,
            personIdentPasient = receivedDialogmelding.personNrPasient,
            personIdentBehandler = receivedDialogmelding.personNrLege,
            legekontorOrgNr = receivedDialogmelding.legekontorOrgNr,
            legekontorHerId = receivedDialogmelding.legekontorHerId,
            legekontorOrgName = receivedDialogmelding.legekontorOrgName,
            legehpr = avsenderBehandler?.hprId,
            dialogmelding = receivedDialogmelding.dialogmelding.let { dialogmelding ->
                if (avsenderBehandler == null) dialogmelding else dialogmelding.copy(
                    navnHelsepersonell = avsenderBehandler.getNavn(fallback = dialogmelding.navnHelsepersonell),
                )
            },
            antallVedlegg = antallVedlegg,
            journalpostId = journalpostId,
            fellesformatXML = receivedDialogmelding.fellesformat?.let { cloneAndPrune(it) },
        )
    }

    fun cloneAndPrune(fellesformatString: String): String {
        val fellesformat = safeUnmarshal(fellesformatString).also {
            it.removeVedlegg()
        }
        return StringWriter().use {
            fellesformatJaxBContext.createMarshaller().apply {
                setProperty(Marshaller.JAXB_ENCODING, "UTF-8")
            }.marshal(fellesformat, it)
            it.toString()
        }
    }

    companion object {
        const val DIALOGMELDING_TOPIC = "teamsykefravr.dialogmelding"
        private val log = LoggerFactory.getLogger(DialogmeldingProducer::class.java)
    }
}

private fun String.toKafkaMsgType(): String =
    when (this) {
        "DIALOG_SVAR_FORESPORSEL_NAV" -> "DIALOG_SVAR"
        else -> this
    }

fun XMLEIFellesformat.removeVedlegg() {
    val outerMsgHead = this.get<XMLMsgHead>()
    val firstXmlDoc = outerMsgHead.document.firstOrNull { it.refDoc.msgType.v == "XML" }
    val innerMsgHead = firstXmlDoc?.refDoc?.content?.any?.firstOrNull { it is XMLMsgHead } as? XMLMsgHead
    if (innerMsgHead != null) {
        innerMsgHead.document.removeAll { it.isVedlegg() }
    } else {
        outerMsgHead.document.removeAll { it.isVedlegg() }
    }
}
