package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class OffersTest {
    static final UUID ALICE = UUID.randomUUID(), BOB = UUID.randomUUID(), EVE = UUID.randomUUID();

    @Test
    void anOfferIsTakenOnce() {
        Offers o = new Offers();
        assertTrue(o.make(BOB, ALICE, 7, 1000));
        assertEquals(new Offers.Offer(ALICE, 7, 1000 + Offers.LASTS_MS), o.take(BOB, 2000));
        assertNull(o.take(BOB, 2000));
        assertNull(o.take(EVE, 2000));
    }

    @Test
    void itExpires() {
        Offers o = new Offers();
        o.make(BOB, ALICE, 7, 1000);
        assertNull(o.take(BOB, 1001 + Offers.LASTS_MS));
    }

    /** So the Accept in chat can't turn out to be for another camp than it says. */
    @Test
    void aWaitingOfferIsntReplaced() {
        Offers o = new Offers();
        o.make(BOB, ALICE, 7, 1000);
        assertFalse(o.make(BOB, EVE, 8, 2000));
        assertEquals(7, o.take(BOB, 3000).camp());
        o.make(BOB, ALICE, 7, 1000);
        assertTrue(o.make(BOB, EVE, 8, 1001 + Offers.LASTS_MS));
    }
}
