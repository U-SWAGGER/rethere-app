package com.rethere.settlement.presentation;

import com.rethere.settlement.application.command.AddExpenseCommand;
import com.rethere.settlement.application.command.ChangeExpenseCommand;
import com.rethere.settlement.application.usecase.ExpenseCommandUseCase;
import com.rethere.settlement.application.usecase.ExpenseListView;
import com.rethere.settlement.application.usecase.ExpenseView;
import com.rethere.settlement.application.usecase.SettlementQueryUseCase;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 지출. 요청과 응답의 모양은 docs/18에 있다.
 *
 * <p>요청을 Map 그대로 넘긴다. 여기서 형식을 정해 받으면 일행이 아닌 사람에게 404가 아니라 400을 주게 된다 (docs/20 7장).
 */
@RestController
@RequestMapping("/api/trips/{tripId}/expenses")
class ExpenseController {

    private final ExpenseCommandUseCase commands;
    private final SettlementQueryUseCase queries;

    ExpenseController(ExpenseCommandUseCase commands, SettlementQueryUseCase queries) {
        this.commands = commands;
        this.queries = queries;
    }

    @GetMapping
    ExpenseListView list(@PathVariable int tripId) {
        return queries.expenses(tripId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ExpenseView create(@PathVariable int tripId, @RequestBody Map<String, Object> body) {
        return commands.add(new AddExpenseCommand(tripId, body));
    }

    @PatchMapping("/{id}")
    ExpenseView update(@PathVariable int tripId, @PathVariable int id, @RequestBody Map<String, Object> body) {
        return commands.change(new ChangeExpenseCommand(tripId, id, body));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable int tripId, @PathVariable int id) {
        commands.remove(tripId, id);
    }
}
