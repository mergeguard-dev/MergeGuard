package shop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class OrderTest {
    @Test
    void 할인만큼_결제_금액이_줄어든다() {
        assertEquals(70, new Order("O1", 100, 100).minus(30).payable());
    }
}
