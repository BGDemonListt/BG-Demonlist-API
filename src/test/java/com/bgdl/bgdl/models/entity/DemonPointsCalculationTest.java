package com.bgdl.bgdl.models.entity;

import com.bgdl.bgdl.exceptions.demon.DemonInvalidPositionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemonPointsCalculationTest {
    private static final double EPSILON = 1e-12;

    @Test
    void calculatesExpectedPointsAcrossAllTiersAndBoundaries() {
        assertEquals(323.0, Demon.calculatePoints(1), EPSILON);
        assertEquals(322.2 * 0.945 + 0.8, Demon.calculatePoints(2), EPSILON);
        assertEquals(322.2 * Math.pow(0.945, 19) + 0.8, Demon.calculatePoints(20), EPSILON);
        assertEquals(106.2 * 0.9882, Demon.calculatePoints(21), EPSILON);
        assertEquals(106.2 * Math.pow(0.9882, 380), Demon.calculatePoints(400), EPSILON);
        assertEquals(1.0, Demon.calculatePoints(401), EPSILON);
        assertEquals(1.0, Demon.calculatePoints(1000), EPSILON);
    }

    @Test
    void pointsDecreaseStrictlyThroughPosition401ThenStayFlatAtOne() {
        for (int position = 1; position <= 400; position++) {
            assertTrue(Demon.calculatePoints(position) > Demon.calculatePoints(position + 1),
                    "Expected position " + position + " to award more points than " + (position + 1));
        }
        assertEquals(1.0, Demon.calculatePoints(401), EPSILON);
        assertEquals(1.0, Demon.calculatePoints(402), EPSILON);
    }

    @Test
    void recalculatePointsAssignsCalculatedPointsFromEntityPosition() {
        Demon demon = new Demon();
        demon.setPosition(25);

        demon.recalculatePoints();

        assertEquals(106.2 * Math.pow(0.9882, 5), demon.getPoints(), EPSILON);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void rejectsNonPositivePositions(int invalidPosition) {
        assertThrows(DemonInvalidPositionException.class, () -> Demon.calculatePoints(invalidPosition));

        Demon demon = new Demon();
        demon.setPosition(invalidPosition);
        assertThrows(DemonInvalidPositionException.class, demon::recalculatePoints);
    }
}
