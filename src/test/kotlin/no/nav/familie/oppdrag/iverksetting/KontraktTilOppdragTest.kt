package no.nav.familie.oppdrag.iverksetting

import no.nav.familie.kontrakter.felles.jsonMapper
import no.nav.familie.kontrakter.felles.oppdrag.Opphør
import no.nav.familie.kontrakter.felles.oppdrag.Utbetalingsoppdrag
import no.nav.familie.kontrakter.felles.oppdrag.Utbetalingsperiode
import no.nav.familie.oppdrag.util.TestUtbetalingsoppdrag.utbetalingsoppdragMedTilfeldigAktoer
import no.trygdeetaten.skjema.oppdrag.Oppdrag110
import no.trygdeetaten.skjema.oppdrag.OppdragsLinje150
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import tools.jackson.databind.node.ObjectNode
import java.math.BigDecimal
import java.time.LocalDate

class KontraktTilOppdragTest {
    private val iDag: LocalDate = LocalDate.now()

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `løpende periode og opphør mappes uten sluttdato`(eksplisittNull: Boolean) {
        val mal = utbetalingsoppdragMedTilfeldigAktoer()
        val løpendePeriode = mal.utbetalingsperiode.single().copy(vedtakdatoTom = null, opphør = null)
        val utbetalingsoppdrag =
            mal.copy(
                utbetalingsperiode =
                    listOf(
                        løpendePeriode,
                        løpendePeriode.copy(erEndringPåEksisterendePeriode = true, opphør = Opphør(iDag)),
                    ),
            )

        val json = jsonMapper.valueToTree<ObjectNode>(utbetalingsoppdrag)
        json["utbetalingsperiode"].forEach {
            val periode = it as ObjectNode
            if (eksplisittNull) periode.putNull("vedtakdatoTom") else periode.remove("vedtakdatoTom")
        }
        val deserialisert = jsonMapper.treeToValue(json, Utbetalingsoppdrag::class.java)
        val oppdrag110 = OppdragMapper().tilOppdrag110(deserialisert)

        assertNull(oppdrag110.oppdragsLinje150[0].datoVedtakTom)
        assertNull(oppdrag110.oppdragsLinje150[1].datoVedtakTom)
        assertEquals(iDag.toXMLDate(), oppdrag110.oppdragsLinje150[1].datoStatusFom)
        val xml = Jaxb.tilXml(OppdragMapper().tilOppdrag(oppdrag110))
        assertThat(xml).doesNotContain("datoVedtakTom")
    }

    @Test
    fun mappeVedtaketTilMariBerg() {
        val utbetalingsperiode1 =
            Utbetalingsperiode(
                erEndringPåEksisterendePeriode = false,
                opphør = null,
                periodeId = 1,
                forrigePeriodeId = null,
                datoForVedtak = iDag,
                klassifisering = "BATR",
                vedtakdatoFom = iDag,
                vedtakdatoTom = iDag.plusYears(6),
                sats = BigDecimal.valueOf(1354L),
                satsType = Utbetalingsperiode.SatsType.MND,
                utbetalesTil = "12345678911",
                behandlingId = 987654321L,
            )

        val utbetalingsperiode2 =
            Utbetalingsperiode(
                erEndringPåEksisterendePeriode = false,
                opphør = null,
                periodeId = 2,
                forrigePeriodeId = 1,
                datoForVedtak = iDag,
                klassifisering = "BATR",
                vedtakdatoFom = iDag.plusYears(6).plusMonths(1),
                vedtakdatoTom = iDag.plusYears(12).plusMonths(1),
                sats = BigDecimal.valueOf(1054L),
                satsType = Utbetalingsperiode.SatsType.MND,
                utbetalesTil = "12345678911",
                behandlingId = 987654321L,
                utbetalingsgrad = 60,
            )

        val utbetalingsoppdrag =
            Utbetalingsoppdrag(
                kodeEndring = Utbetalingsoppdrag.KodeEndring.NY,
                fagSystem = "BA",
                saksnummer = "12345678",
                aktoer = "12345678911",
                saksbehandlerId = "Z992991",
                utbetalingsperiode = listOf(utbetalingsperiode1, utbetalingsperiode2),
            )

        val oppdrag110 = OppdragMapper().tilOppdrag110(utbetalingsoppdrag)

        assertOppdrag110(utbetalingsoppdrag, oppdrag110)
        assertOppdragslinje150(utbetalingsperiode1, utbetalingsoppdrag, oppdrag110.oppdragsLinje150[0])
        assertOppdragslinje150(utbetalingsperiode2, utbetalingsoppdrag, oppdrag110.oppdragsLinje150[1])
    }

    @Test
    fun mappeOpphørPåVedtaketTilMariBerg() {
        val utbetalingsperiode1 =
            Utbetalingsperiode(
                erEndringPåEksisterendePeriode = true,
                opphør = Opphør(iDag.plusMonths(1)),
                periodeId = 3,
                forrigePeriodeId = 2,
                datoForVedtak = iDag,
                klassifisering = "BATR",
                vedtakdatoFom = iDag,
                vedtakdatoTom = iDag.plusYears(2),
                sats = BigDecimal.valueOf(1354L),
                satsType = Utbetalingsperiode.SatsType.MND,
                utbetalesTil = "12345678911",
                behandlingId = 987654321L,
            )
        val utbetalingsoppdrag =
            Utbetalingsoppdrag(
                kodeEndring = Utbetalingsoppdrag.KodeEndring.ENDR,
                fagSystem = "BA",
                saksnummer = "12345678",
                aktoer = "12345678911",
                saksbehandlerId = "Z992991",
                utbetalingsperiode = listOf(utbetalingsperiode1),
            )

        val oppdrag110 = OppdragMapper().tilOppdrag110(utbetalingsoppdrag)

        assertOppdrag110(utbetalingsoppdrag, oppdrag110)
        assertOppdragslinje150(utbetalingsperiode1, utbetalingsoppdrag, oppdrag110.oppdragsLinje150[0])
    }

    private fun assertOppdrag110(
        utbetalingsoppdrag: Utbetalingsoppdrag,
        oppdrag110: Oppdrag110,
    ) {
        assertEquals(OppdragSkjemaConstants.KODE_AKSJON, oppdrag110.kodeAksjon)
        assertEquals(utbetalingsoppdrag.kodeEndring.name, oppdrag110.kodeEndring.toString())
        assertEquals(utbetalingsoppdrag.fagSystem, oppdrag110.kodeFagomraade)
        assertEquals(utbetalingsoppdrag.saksnummer, oppdrag110.fagsystemId)
        assertEquals(UtbetalingsfrekvensKode.MÅNEDLIG.kode, oppdrag110.utbetFrekvens)
        assertEquals(utbetalingsoppdrag.aktoer, oppdrag110.oppdragGjelderId)
        assertEquals(OppdragSkjemaConstants.OPPDRAG_GJELDER_DATO_FOM.toXMLDate(), oppdrag110.datoOppdragGjelderFom)
        assertEquals(utbetalingsoppdrag.saksbehandlerId, oppdrag110.saksbehId)
        assertEquals(utbetalingsoppdrag.fagSystem, oppdrag110.avstemming115.kodeKomponent)
        assertEquals(
            utbetalingsoppdrag.avstemmingTidspunkt.format(OppdragMapper().tidspunktFormatter),
            oppdrag110.avstemming115.nokkelAvstemming,
        )
        assertEquals(
            utbetalingsoppdrag.avstemmingTidspunkt.format(OppdragMapper().tidspunktFormatter),
            oppdrag110.avstemming115.tidspktMelding,
        )
        assertEquals(OppdragSkjemaConstants.ENHET_TYPE, oppdrag110.oppdragsEnhet120[0].typeEnhet)
        assertEquals(OppdragSkjemaConstants.ENHET, oppdrag110.oppdragsEnhet120[0].enhet)
        assertEquals(OppdragSkjemaConstants.ENHET_DATO_FOM.toXMLDate(), oppdrag110.oppdragsEnhet120[0].datoEnhetFom)
    }

    private fun assertOppdragslinje150(
        utbetalingsperiode: Utbetalingsperiode,
        utbetalingsoppdrag: Utbetalingsoppdrag,
        oppdragsLinje150: OppdragsLinje150,
    ) {
        assertEquals(
            if (utbetalingsperiode.erEndringPåEksisterendePeriode) {
                EndringsKode.ENDRING.kode
            } else {
                EndringsKode.NY.kode
            },
            oppdragsLinje150.kodeEndringLinje,
        )
        assertOpphør(utbetalingsperiode, oppdragsLinje150)
        assertEquals(utbetalingsperiode.datoForVedtak.toString(), oppdragsLinje150.vedtakId)
        assertEquals(
            utbetalingsoppdrag.saksnummer + utbetalingsperiode.periodeId.toString(),
            oppdragsLinje150.delytelseId,
        )
        assertEquals(utbetalingsperiode.klassifisering, oppdragsLinje150.kodeKlassifik)
        assertEquals(utbetalingsperiode.vedtakdatoFom.toXMLDate(), oppdragsLinje150.datoVedtakFom)
        assertEquals(utbetalingsperiode.vedtakdatoTom?.toXMLDate(), oppdragsLinje150.datoVedtakTom)
        assertEquals(utbetalingsperiode.sats, oppdragsLinje150.sats)
        assertEquals(OppdragSkjemaConstants.FRADRAG_TILLEGG, oppdragsLinje150.fradragTillegg)
        assertEquals(utbetalingsperiode.satsType.name, oppdragsLinje150.typeSats)
        assertEquals(OppdragSkjemaConstants.BRUK_KJØREPLAN_DEFAULT, oppdragsLinje150.brukKjoreplan)
        assertEquals(utbetalingsoppdrag.saksbehandlerId, oppdragsLinje150.saksbehId)
        assertEquals(utbetalingsoppdrag.aktoer, oppdragsLinje150.utbetalesTilId)
        assertEquals(utbetalingsperiode.behandlingId.toString(), oppdragsLinje150.henvisning)
        assertEquals(utbetalingsoppdrag.saksbehandlerId, oppdragsLinje150.attestant180[0].attestantId)
        assertEquals(
            utbetalingsperiode.utbetalingsgrad,
            oppdragsLinje150.grad170
                .firstOrNull()
                ?.grad
                ?.toInt(),
        )

        if (utbetalingsperiode.forrigePeriodeId !== null && !utbetalingsperiode.erEndringPåEksisterendePeriode) {
            assertEquals(
                utbetalingsoppdrag.saksnummer + utbetalingsperiode.forrigePeriodeId.toString(),
                oppdragsLinje150.refDelytelseId,
            )
        }
    }

    private fun assertOpphør(
        utbetalingsperiode: Utbetalingsperiode,
        oppdragsLinje150: OppdragsLinje150,
    ) {
        if (utbetalingsperiode.opphør == null) {
            assertEquals(utbetalingsperiode.opphør, oppdragsLinje150.kodeStatusLinje)
            assertEquals(utbetalingsperiode.opphør, oppdragsLinje150.datoStatusFom)
        } else {
            utbetalingsperiode.opphør?.let {
                assertEquals("OPPH", oppdragsLinje150.kodeStatusLinje.name)
                assertEquals(it.opphørDatoFom.toXMLDate(), oppdragsLinje150.datoStatusFom)
            }
        }
    }
}
