package vn.sccs.fusion;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class FusionCalculationTest {
    private final Map<String,Double> refs=Map.of("COCA",350.0,"STING",340.0);
    private final List<FusionCalculation.Sample> samples=List.of(
        new FusionCalculation.Sample(1,3500),new FusionCalculation.Sample(2,3501),new FusionCalculation.Sample(3,3499),
        new FusionCalculation.Sample(5000,3150),new FusionCalculation.Sample(5001,3151),new FusionCalculation.Sample(5002,3149));
    @Test void matchesTakeAndRejectsWeightMismatch() {
        var events=List.of(new FusionCalculation.Event("COCA","TAKE",2000,0.95));
        var matched=FusionCalculation.evaluate(events,samples,refs,20,5);
        assertEquals("MATCHED",matched.status()); assertEquals(-350,matched.measuredDelta(),0.01);
        assertEquals(Map.of("COCA",1),matched.basket());
        assertEquals("NEEDS_REVIEW",FusionCalculation.evaluate(events,samples,Map.of("COCA",700.0),20,5).status());
    }
    @Test void returnsCancelAndMissingDataWaits() {
        var events=List.of(new FusionCalculation.Event("COCA","TAKE",2000,0.95),new FusionCalculation.Event("COCA","RETURN",3000,0.95));
        assertEquals("WAITING_WEIGHT",FusionCalculation.evaluate(events,List.of(),refs,20,5).status());
        var result=FusionCalculation.evaluate(events,samples,refs,20,5);
        assertTrue(result.basket().isEmpty()); assertEquals(0,result.expectedDelta(),0.01);
        assertEquals("NEEDS_REVIEW",result.status());
    }
    @Test void unknownSkuAndUnstableScaleNeedReviewOrWait() {
        assertEquals("NEEDS_REVIEW",FusionCalculation.evaluate(List.of(new FusionCalculation.Event("X","TAKE",2000,0.9)),samples,refs,20,5).status());
        assertEquals("WAITING_WEIGHT",FusionCalculation.evaluate(List.of(new FusionCalculation.Event("COCA","TAKE",2000,0.9)),samples,refs,20,0.1).status());
    }
    @Test void comparesSeparatedActionsEvenWhenSessionTotalCancels() {
        var events=List.of(new FusionCalculation.Event("COCA","TAKE",3000,0.95),
            new FusionCalculation.Event("COCA","RETURN",10000,0.95));
        var weights=List.of(new FusionCalculation.Sample(0,3500),new FusionCalculation.Sample(500,3500),new FusionCalculation.Sample(1000,3500),
            new FusionCalculation.Sample(4000,2800),new FusionCalculation.Sample(4500,2800),new FusionCalculation.Sample(5000,2800),
            new FusionCalculation.Sample(11000,3500),new FusionCalculation.Sample(11500,3500),new FusionCalculation.Sample(12000,3500));
        var result=FusionCalculation.evaluate(events,weights,refs,20,5,12000);
        assertEquals(2,result.groups().size());
        assertEquals("NEEDS_REVIEW",result.status());
        assertEquals(0,result.measuredDelta(),0.01);
        assertEquals(350,result.groups().getFirst().deviation(),0.01);
    }
    @Test void reportsMissingRecentWeight() {
        var result=FusionCalculation.evaluate(List.of(new FusionCalculation.Event("COCA","TAKE",3000,0.95)),
            List.of(),refs,20,5,20000);
        assertEquals("NO_SCALE_DATA",result.status());
    }
}
