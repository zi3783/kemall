package com.kemall.marketing.calculation.controller;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import com.kemall.marketing.calculation.application.command.CalculationCommand;
import com.kemall.marketing.calculation.application.dto.CalculationResp;
import com.kemall.marketing.calculation.application.service.CalculationAppService;
import com.kemall.marketing.calculation.application.service.CalculationQueryAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消费者营销试算接口。
 *
 * <p>试算仅生成快照，不代表优惠已生效，也不会锁定优惠券。</p>
 */
@Tag(name = "消费者-营销试算")
@RestController
@RequestMapping("/v1/marketing/consumer/calculations")
@RequiredArgsConstructor
public class ConsumerCalculationController {

    private final CalculationAppService calculationAppService;
    private final CalculationQueryAppService calculationQueryAppService;

    @Operation(summary = "执行营销试算")
    @PostMapping
    public Result<CalculationResp> calculate(@Valid @RequestBody CalculationCommand cmd) {
        ConsumerSpaceContext space = UserContext.requiredConsumerSpace();
        long userId = UserContext.required().getUserId();
        return Result.success(calculationAppService.calculate(cmd, space.getTenantId(), userId));
    }

    @Operation(summary = "查询试算结果")
    @GetMapping("/{calculationNo}")
    public Result<CalculationResp> detail(@PathVariable String calculationNo) {
        ConsumerSpaceContext space = UserContext.requiredConsumerSpace();
        long userId = UserContext.required().getUserId();
        return Result.success(calculationQueryAppService.detail(space.getTenantId(), userId, calculationNo));
    }
}
