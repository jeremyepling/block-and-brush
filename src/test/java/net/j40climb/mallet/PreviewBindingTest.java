package net.j40climb.mallet;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PreviewBindingTest {
    @Test void onlyTheQuotedContextCanConfirm() {
        var owner = UUID.randomUUID();
        var stack = new String("brush");
        var quote = new PreviewBinding<>(19,owner,"overworld",2,stack,true);
        assertTrue(quote.matches(new PreviewBinding<>(19,owner,"overworld",2,stack,true),true));
        assertFalse(quote.matches(quote,false));
        assertFalse(quote.matches(new PreviewBinding<>(20,owner,"overworld",2,stack,true),true));
        assertFalse(quote.matches(new PreviewBinding<>(19,UUID.randomUUID(),"overworld",2,stack,true),true));
        assertFalse(quote.matches(new PreviewBinding<>(19,owner,"nether",2,stack,true),true));
        assertFalse(quote.matches(new PreviewBinding<>(19,owner,"overworld",4,stack,true),true));
        assertFalse(quote.matches(new PreviewBinding<>(19,owner,"overworld",2,new String(stack),true),true));
        var survival = new PreviewBinding<>(19,owner,"overworld",2,stack,false);
        assertFalse(quote.matches(survival,true));
        assertFalse(survival.matches(quote,true));
    }
}
