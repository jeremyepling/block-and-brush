package net.j40climb.mallet;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PreviewOfferTest {
    @Test void retargetingRevokesTheDisplayedPlanEvenWhileAReplacementIsOffered() {
        var offers = new PreviewOffer<String>();
        offers.offer(7,"first");
        assertEquals("first",offers.display(7));
        offers.offer(8,"second");
        offers.withdrawDisplay();
        assertNull(offers.take(7));
        assertNull(offers.display(7));
        assertEquals("second",offers.display(8));
        assertNull(offers.display(8));
        assertEquals("second",offers.take(8));
        assertNull(offers.take(8));
    }

    @Test void pinningCancelsARefreshWithoutLosingTheDisplayedRevision() {
        var offers = new PreviewOffer<String>();
        offers.offer(1,"anchor");
        offers.display(1);
        offers.offer(2,"refresh");
        offers.withdrawOffer();
        assertNull(offers.display(2));
        assertEquals("anchor",offers.take(1));
        assertNull(offers.take(1));
    }
}
