package com.example.stockroom;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final Store store;

    public ProductController(Store store) {
        this.store = store;
    }

    /** 입고. 같은 id로 다시 부르면 수량을 덮어쓴다. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Product receive(@RequestBody Product product) {
        store.saveProduct(product);
        return product;
    }

    @GetMapping
    public List<Product> list() {
        return store.products();
    }
}
