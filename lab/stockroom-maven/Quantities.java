package com.example.common;

/** 앱과 따로 빌드되는 작은 모듈. 실행 jar를 고를 때 jar가 둘 생기게 하려고 둔다. */
public final class Quantities {
    private Quantities() {
    }

    public static boolean positive(int qty) {
        return qty > 0;
    }
}
