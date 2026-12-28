package com.rethere.settlement.presentation;

import com.rethere.settlement.application.usecase.SettlementQueryUseCase;
import com.rethere.settlement.application.usecase.SettlementView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 누가 누구에게 얼마를 보낼지 보여준다. 응답의 모양은 docs/18에 있다. */
@RestController
@RequestMapping("/api/trips/{tripId}/settlement")
class SettlementController {

    private final SettlementQueryUseCase queries;

    SettlementController(SettlementQueryUseCase queries) {
        this.queries = queries;
    }

    @GetMapping
    SettlementView get(@PathVariable int tripId) {
        return queries.settlement(tripId);
    }
}
