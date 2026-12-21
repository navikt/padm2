package no.nav.syfo.kafka

import io.mockk.*
import java.time.LocalDateTime
import java.util.UUID
import no.nav.helse.eiFellesformat2.XMLEIFellesformat
import no.nav.helse.eiFellesformat2.XMLMottakenhetBlokk
import no.nav.helse.msgHead.XMLMsgHead
import no.nav.syfo.kafka.helsemelding.generateIncomingDialogMessageJson
import no.nav.syfo.kafka.helsemelding.receivedDialogmeldingFromHelsemelding
import no.nav.syfo.model.*
import no.nav.syfo.util.*
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.ZoneOffset

internal class DialogmeldingProducerTest {

    lateinit var kafkaProducerMock: KafkaProducer<String, DialogmeldingForKafka>
    lateinit var dialogmeldingProducer: DialogmeldingProducer
    lateinit var fellesformat: XMLEIFellesformat
    lateinit var receivedDialogmelding: ReceivedDialogmelding
    lateinit var msgHead: XMLMsgHead
    lateinit var journalpostId: String

    @BeforeEach
    fun before() {
        kafkaProducerMock = mockk<KafkaProducer<String, DialogmeldingForKafka>>(relaxed = true)
        dialogmeldingProducer = DialogmeldingProducer(
            kafkaProducerDialogmelding = kafkaProducerMock,
        )
    }

    @Test
    internal fun `Tester mapping fra fellesformat til Kafka topic`() {
        setupTestData(getFileAsStringISO88591("src/test/resources/dialogmelding_dialog_notat.xml"))

        dialogmeldingProducer.sendDialogmelding(
            receivedDialogmelding = receivedDialogmelding,
            avsenderBehandler = null,
            journalpostId = journalpostId,
            antallVedlegg = fellesformat.calculateNumberOfVedlegg(),
        )
        val slot = slot<ProducerRecord<String, DialogmeldingForKafka>>()

        verify { kafkaProducerMock.send(capture(slot)) }

        val producerRecord = slot.captured
        assertEquals("teamsykefravr.dialogmelding", producerRecord.topic())
        assertEquals(msgHead.msgInfo.msgId, producerRecord.key() as String)
        val dialogmeldingForKafka = producerRecord.value()
        assertEquals(msgHead.msgInfo.msgId, dialogmeldingForKafka.msgId)
        assertEquals("DIALOG_NOTAT", dialogmeldingForKafka.msgType)
        assertEquals(0, dialogmeldingForKafka.antallVedlegg)
        assertEquals(msgHead.msgInfo.conversationRef.refToConversation, dialogmeldingForKafka.conversationRef)
        assertEquals(msgHead.msgInfo.conversationRef.refToParent, dialogmeldingForKafka.parentRef)
    }

    @Test
    internal fun `Kafka-melding bruker hpr og navn fra signerende lege`() {
        setupTestData(getFileAsStringISO88591("src/test/resources/dialogmelding_dialog_notat.xml"))
        val signerendeLege = Behandler(
            fnr = receivedDialogmelding.personNrLege,
            hprId = "7654321",
            fornavn = "Signe",
            mellomnavn = null,
            etternavn = "Signerende",
        )

        val dialogmeldingForKafka = dialogmeldingProducer.createDialogmeldingForKafka(
            receivedDialogmelding = receivedDialogmelding,
            avsenderBehandler = signerendeLege,
            journalpostId = journalpostId,
            antallVedlegg = 0,
        )

        assertEquals(receivedDialogmelding.personNrLege, dialogmeldingForKafka.personIdentBehandler)
        assertEquals("7654321", dialogmeldingForKafka.legehpr)
        assertEquals("Signe Signerende", dialogmeldingForKafka.dialogmelding.navnHelsepersonell)
    }

    @Test
    internal fun `Kafka-melding for dialogmelding fra Helsemelding har ikke fellesformatXML`() {
        val msgId = UUID.randomUUID().toString()
        val fraHelsemelding = receivedDialogmeldingFromHelsemelding(
            dialogmeldingId = UUID.randomUUID().toString(),
            kafkaMelding = generateIncomingDialogMessageJson(id = msgId),
        )

        val dialogmeldingForKafka = dialogmeldingProducer.createDialogmeldingForKafka(
            receivedDialogmelding = fraHelsemelding,
            avsenderBehandler = null,
            journalpostId = "123",
            antallVedlegg = 1,
        )

        assertEquals(msgId, dialogmeldingForKafka.msgId)
        assertEquals(1, dialogmeldingForKafka.antallVedlegg)
        assertNull(dialogmeldingForKafka.fellesformatXML)
    }

    @Test
    internal fun `Tester mapping fra fellesformat til Kafka topic manglende conversationRef`() {
        setupTestData(getFileAsStringISO88591("src/test/resources/dialogmelding_dialog_notat_dnr.xml"))

        dialogmeldingProducer.sendDialogmelding(
            receivedDialogmelding = receivedDialogmelding,
            avsenderBehandler = null,
            journalpostId = journalpostId,
            antallVedlegg = fellesformat.calculateNumberOfVedlegg(),
        )
        val slot = slot<ProducerRecord<String, DialogmeldingForKafka>>()

        verify { kafkaProducerMock.send(capture(slot)) }

        val producerRecord = slot.captured
        assertEquals("teamsykefravr.dialogmelding", producerRecord.topic())
        assertEquals(msgHead.msgInfo.msgId, producerRecord.key() as String)
        val dialogmeldingForKafka = producerRecord.value()
        assertEquals(msgHead.msgInfo.msgId, dialogmeldingForKafka.msgId)
        assertEquals("DIALOG_NOTAT", dialogmeldingForKafka.msgType)
        assertEquals(0, dialogmeldingForKafka.antallVedlegg)
        assertNull(dialogmeldingForKafka.conversationRef)
        assertNull(dialogmeldingForKafka.parentRef)
    }

    @Test
    internal fun `Tester mapping fra fellesformat til Kafka topic med vedlegg`() {
        setupTestData(getFileAsStringISO88591("src/test/resources/dialogmelding_dialog_notat_vedlegg.xml"))

        dialogmeldingProducer.sendDialogmelding(
            receivedDialogmelding = receivedDialogmelding,
            avsenderBehandler = null,
            journalpostId = journalpostId,
            antallVedlegg = fellesformat.calculateNumberOfVedlegg(),
        )
        val slot = slot<ProducerRecord<String, DialogmeldingForKafka>>()

        verify { kafkaProducerMock.send(capture(slot)) }

        val producerRecord = slot.captured
        assertEquals("teamsykefravr.dialogmelding", producerRecord.topic())
        assertEquals(msgHead.msgInfo.msgId, producerRecord.key() as String)
        val dialogmeldingForKafka = producerRecord.value()
        assertEquals(msgHead.msgInfo.msgId, dialogmeldingForKafka.msgId)
        assertEquals("DIALOG_NOTAT", dialogmeldingForKafka.msgType)
        assertEquals(2, dialogmeldingForKafka.antallVedlegg)

        val fellesformatFromKafkaMessage = safeUnmarshal(dialogmeldingForKafka.fellesformatXML!!)
        assertEquals(0, fellesformatFromKafkaMessage.calculateNumberOfVedlegg())
    }

    @Test
    internal fun `Tester mapping fra fellesformat til Kafka topic med vedlegg med mimetype jpg`() {
        setupTestData(
            getFileAsStringISO88591("src/test/resources/dialogmelding_dialog_notat_vedlegg.xml").replace("application/pdf", "image/jpg")
        )

        dialogmeldingProducer.sendDialogmelding(
            receivedDialogmelding = receivedDialogmelding,
            avsenderBehandler = null,
            journalpostId = journalpostId,
            antallVedlegg = fellesformat.calculateNumberOfVedlegg(),
        )
        val slot = slot<ProducerRecord<String, DialogmeldingForKafka>>()

        verify { kafkaProducerMock.send(capture(slot)) }

        val producerRecord = slot.captured
        assertEquals("teamsykefravr.dialogmelding", producerRecord.topic())
        assertEquals(msgHead.msgInfo.msgId, producerRecord.key() as String)
        val dialogmeldingForKafka = producerRecord.value()
        assertEquals(msgHead.msgInfo.msgId, dialogmeldingForKafka.msgId)
        assertEquals("DIALOG_NOTAT", dialogmeldingForKafka.msgType)
        assertEquals(2, dialogmeldingForKafka.antallVedlegg)

        val fellesformatFromKafkaMessage = safeUnmarshal(dialogmeldingForKafka.fellesformatXML!!)
        assertEquals(0, fellesformatFromKafkaMessage.calculateNumberOfVedlegg())
    }

    @Test
    internal fun `Tester mapping fra fellesformat til Kafka topic med vedlegg med mimetype pjpeg`() {
        setupTestData(
            getFileAsStringISO88591("src/test/resources/dialogmelding_dialog_notat_vedlegg_pjpeg.xml")
        )

        dialogmeldingProducer.sendDialogmelding(
            receivedDialogmelding = receivedDialogmelding,
            avsenderBehandler = null,
            journalpostId = journalpostId,
            antallVedlegg = fellesformat.calculateNumberOfVedlegg(),
        )
        val slot = slot<ProducerRecord<String, DialogmeldingForKafka>>()

        verify { kafkaProducerMock.send(capture(slot)) }

        val producerRecord = slot.captured
        assertEquals("teamsykefravr.dialogmelding", producerRecord.topic())
        assertEquals(msgHead.msgInfo.msgId, producerRecord.key() as String)
        val dialogmeldingForKafka = producerRecord.value()
        assertEquals(msgHead.msgInfo.msgId, dialogmeldingForKafka.msgId)
        assertEquals("DIALOG_NOTAT", dialogmeldingForKafka.msgType)
        assertEquals(2, dialogmeldingForKafka.antallVedlegg)

        val fellesformatFromKafkaMessage = safeUnmarshal(dialogmeldingForKafka.fellesformatXML!!)
        assertEquals(0, fellesformatFromKafkaMessage.calculateNumberOfVedlegg())
    }

    @Test
    internal fun `Tester mapping fra fellesformat til Kafka topic for svar dialogmote`() {
        setupTestData(getFileAsStringISO88591("src/test/resources/dialogmelding_dialog_svar_innkalling_dialogmote.xml"))

        dialogmeldingProducer.sendDialogmelding(
            receivedDialogmelding = receivedDialogmelding,
            avsenderBehandler = null,
            journalpostId = journalpostId,
            antallVedlegg = fellesformat.calculateNumberOfVedlegg(),
        )
        val slot = slot<ProducerRecord<String, DialogmeldingForKafka>>()

        verify { kafkaProducerMock.send(capture(slot)) }

        val producerRecord = slot.captured
        assertEquals("teamsykefravr.dialogmelding", producerRecord.topic())
        assertEquals(msgHead.msgInfo.msgId, producerRecord.key() as String)
        val dialogmeldingForKafka = producerRecord.value()
        assertEquals(msgHead.msgInfo.msgId, dialogmeldingForKafka.msgId)
        assertEquals("DIALOG_SVAR", dialogmeldingForKafka.msgType)
        assertEquals(0, dialogmeldingForKafka.antallVedlegg)
        assertEquals("1", dialogmeldingForKafka.dialogmelding.innkallingMoterespons!!.temaKode.v)
    }

    @Test
    internal fun `Normaliserer svar på NAV-foresporsel ved publisering`() {
        setupTestData(
            getFileAsStringISO88591("src/test/resources/dialogmelding_dialog_svar_innkalling_dialogmote.xml")
                .replace("DIALOG_SVAR", "DIALOG_SVAR_FORESPORSEL_NAV")
        )

        val dialogmeldingForKafka = dialogmeldingProducer.createDialogmeldingForKafka(
            receivedDialogmelding = receivedDialogmelding,
            avsenderBehandler = null,
            journalpostId = journalpostId,
            antallVedlegg = 0,
        )

        assertEquals("DIALOG_SVAR_FORESPORSEL_NAV", receivedDialogmelding.msgType)
        assertEquals("DIALOG_SVAR", dialogmeldingForKafka.msgType)
    }

    fun setupTestData(inputMessageText: String) {
        fellesformat = safeUnmarshal(inputMessageText)

        val dialogmeldingId = UUID.randomUUID().toString()
        val emottakblokk = fellesformat.get<XMLMottakenhetBlokk>()
        val ediLoggId = emottakblokk.ediLoggId
        val msgId = fellesformat.get<XMLMsgHead>().msgInfo.msgId

        val legekontorOrgNr = extractOrganisationNumberFromSender(fellesformat)?.id
        val innbyggerident = extractInnbyggerident(fellesformat)!!
        val personNumberDoctor = emottakblokk.avsenderFnrFraDigSignatur
        val legekontorOrgName = extractSenderOrganisationName(fellesformat)
        val legekontorHerId = extractOrganisationHerNumberFromSender(fellesformat)?.id
        val dialogmeldingType = findDialogmeldingType(emottakblokk.ebService, emottakblokk.ebAction)

        val dialomeldingxml = extractDialogmelding(fellesformat)
        val signaturDato = LocalDateTime.of(2017, 11, 5, 0, 0, 0)
        val navnHelsePersonellNavn = "Per Hansen"

        val dialogmelding = dialomeldingxml.toDialogmelding(
            dialogmeldingId = dialogmeldingId,
            dialogmeldingType = dialogmeldingType,
            signaturDato = signaturDato,
            navnHelsePersonellNavn = navnHelsePersonellNavn
        )
        msgHead = fellesformat.get()
        receivedDialogmelding = ReceivedDialogmelding(
            dialogmelding = dialogmelding,
            dialogmeldingType = dialogmeldingType,
            personNrPasient = innbyggerident,
            personNrLege = personNumberDoctor,
            navLogId = ediLoggId,
            msgId = msgId,
            msgType = msgHead.msgInfo.type.v,
            conversationRef = msgHead.msgInfo.conversationRef?.refToConversation,
            parentRef = msgHead.msgInfo.conversationRef?.refToParent,
            legekontorOrgNr = legekontorOrgNr,
            legekontorOrgName = legekontorOrgName,
            legekontorHerId = legekontorHerId,
            mottattDato = emottakblokk.mottattDatotid.toGregorianCalendar().toZonedDateTime()
                .withZoneSameInstant(
                    ZoneOffset.UTC
                ).toLocalDateTime(),
            source = DialogmeldingSource.EMOTTAK,
            fellesformat = inputMessageText,
        )
        journalpostId = "jpid"
    }
}

fun XMLEIFellesformat.calculateNumberOfVedlegg(): Int {
    return this.get<XMLMsgHead>().document.count { it.isVedlegg() }
}
