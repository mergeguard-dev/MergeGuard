package com.example.stockroom;

/** 상품. stock은 지금 창고에 남은 수량이다. */
public record Product(String id, int stock) {
}
