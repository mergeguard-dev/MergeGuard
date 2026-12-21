package shop;

/** price는 주문 원금, payable은 할인을 뺀 결제 금액. */
public record Order(String id, int price, int payable) {
    public Order minus(int amount) {
        return new Order(id, price, payable - amount);
    }
}
