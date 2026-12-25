package com.neurochess.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PgnImporterTest {
    @Test
    void parsesMainLineAndSkipsCommentsAndVariations() {
        PgnImporter.Game game = PgnImporter.parse("""
                [Event "Test"]
                [Result "1/2-1/2"]

                1. e4 {opening} e5 2. Nf3 (2. Bc4 Nf6 (2... d6)) Nc6 3. Bb5 a6 1/2-1/2
                """);

        assertEquals(Board.START_FEN, game.startingFen());
        assertEquals(List.of("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6"),
                game.moves().stream().map(Move::toUci).toList());
    }

    @Test
    void supportsFenStartingPositionAndPromotion() {
        PgnImporter.Game game = PgnImporter.parse("""
                [SetUp "1"]
                [FEN "4k3/P7/8/8/8/8/8/4K3 w - - 0 42"]

                42. a8=Q+ *
                """);

        assertEquals("4k3/P7/8/8/8/8/8/4K3 w - - 0 42", game.startingFen());
        assertEquals(List.of("a7a8q"), game.moves().stream().map(Move::toUci).toList());
        String exported = PgnExporter.export(game.startingFen(), game.moves(), "*");
        assertEquals(game.moves(), PgnImporter.parse(exported).moves());
        org.junit.jupiter.api.Assertions.assertTrue(exported.contains("42. a8=Q+ *"));
    }

    @Test
    void usesSanDisambiguationToSelectTheCorrectPiece() {
        PgnImporter.Game game = PgnImporter.parse("""
                [FEN "4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1"]

                1. Nbd2 *
                """);

        assertEquals(List.of("b1d2"), game.moves().stream().map(Move::toUci).toList());
        assertThrows(IllegalArgumentException.class, () -> PgnImporter.parse("""
                [FEN "4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1"]

                1. Nd2 *
                """));
    }

    @Test
    void exportsStandardSanThatCanBeImportedAgain() {
        PgnImporter.Game game = PgnImporter.parse("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 *");
        String exported = PgnExporter.export(game.startingFen(), game.moves(), "*");

        assertEquals(game.moves(), PgnImporter.parse(exported).moves());
        org.junit.jupiter.api.Assertions.assertTrue(exported.contains("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 *"));
    }

    @Test
    void rejectsIllegalMovesInsteadOfSilentlyTruncatingTheGame() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PgnImporter.parse("1. e5 *"));
        assertEquals("Invalid PGN move at ply 1: e5", error.getMessage());
    }
}