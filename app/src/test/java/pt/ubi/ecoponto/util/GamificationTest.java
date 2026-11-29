package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneOffset;

public class GamificationTest {

    private static long ms(int ano, int mes, int dia, int hora) {
        return LocalDate.of(ano, mes, dia).atTime(hora, 0).toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private final long hoje = Gamification.dia(ms(2026, 11, 11, 12));

    @Test
    public void streak_comecaEmUmNoPrimeiroUso() {
        assertEquals(1, Gamification.novoStreak(null, hoje, 0));
    }

    @Test
    public void streak_aumentaSeUsouOntem() {
        assertEquals(5, Gamification.novoStreak(hoje - 1, hoje, 4));
    }

    @Test
    public void streak_mantemSeJaUsouHoje() {
        assertEquals(4, Gamification.novoStreak(hoje, hoje, 4));
    }

    @Test
    public void streak_recomecaSeFalhouUmDia() {
        assertEquals(1, Gamification.novoStreak(hoje - 2, hoje, 9));
    }

    @Test
    public void nivel_segueOsLimitesDePontos() {
        assertEquals(Gamification.Nivel.SEMENTE, Gamification.nivel(0));
        assertEquals(Gamification.Nivel.SEMENTE, Gamification.nivel(49));
        assertEquals(Gamification.Nivel.REBENTO, Gamification.nivel(50));
        assertEquals(Gamification.Nivel.GUARDIAO, Gamification.nivel(500));
        assertEquals(Gamification.Nivel.HEROI, Gamification.nivel(5000));
    }

    @Test
    public void progresso_eProximoNivel() {
        assertEquals(50, Gamification.progresso(125)); // a meio entre Rebento (50) e Árvore (200)
        assertEquals(100, Gamification.progresso(1000));
        assertNull(Gamification.proximo(Gamification.Nivel.HEROI));
    }

    @Test
    public void dia_mudaAMeiaNoiteUtc() {
        assertEquals(Gamification.dia(ms(2026, 11, 11, 0)), Gamification.dia(ms(2026, 11, 11, 23)));
        assertEquals(Gamification.dia(ms(2026, 11, 11, 23)) + 1, Gamification.dia(ms(2026, 11, 12, 0)));
    }

    @Test
    public void semana_vaiDeSegundaADomingo() {
        // 9/11/2026 é segunda-feira e 15/11/2026 é domingo.
        long segunda = Gamification.semana(ms(2026, 11, 9, 1));
        assertEquals(segunda, Gamification.semana(ms(2026, 11, 15, 23)));
        assertEquals(segunda + 1, Gamification.semana(ms(2026, 11, 16, 0)));
        assertEquals(segunda - 1, Gamification.semana(ms(2026, 11, 8, 23)));
    }

    @Test
    public void mes_eAnoVezesCemMaisMes() {
        assertEquals(202611, Gamification.mes(ms(2026, 11, 30, 23)));
        assertEquals(202612, Gamification.mes(ms(2026, 12, 1, 0)));
    }
}
