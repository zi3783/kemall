package com.kemall.pay.payment.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.account.api.rpc.AccountFundRpcService;
import com.kemall.account.api.rpc.dto.FundCaptureRpcRequest;
import com.kemall.account.api.rpc.dto.FundFreezeRpcRequest;
import com.kemall.account.api.rpc.dto.FundOperationQueryRpcRequest;
import com.kemall.account.api.rpc.dto.FundOperationRpcResult;
import com.kemall.account.api.rpc.dto.FundReleaseRpcRequest;
import com.kemall.account.api.rpc.dto.FundRpcResult;
import com.kemall.pay.payment.domain.gateway.AccountFundGateway;
import com.kemall.pay.payment.domain.gateway.ProviderExecuteRequest;
import com.kemall.pay.payment.domain.gateway.ProviderExecuteResult;
import com.kemall.pay.payment.domain.gateway.ProviderRefundRequest;
import com.kemall.pay.payment.domain.gateway.ProviderRefundResult;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 账户资金网关 Dubbo 适配器（余额支付通道，providerType=ACCOUNT）。
 *
 * <p>执行编排 = 冻结 → 成功即核销；失败路径见 {@link AccountFundGateway} 契约。
 * Dubbo 异常（超时/网络）一律转换为 UNKNOWN 语义，不向调用方抛出：
 * 冻结前异常 = FAILED 前的未知（无资金动作，按 UNKNOWN 收敛亦安全）；
 * 冻结后异常 = 资金在途，必须保持冻结等待查询确认。</p>
 *
 * <p>幂等约定（与 Account 侧 account_operation 幂等键一一对应）：</p>
 * <ul>
 *   <li>冻结 = attempt requestNo；</li>
 *   <li>核销 = requestNo + "-CAPTURE"；解冻 = requestNo + "-RELEASE"；</li>
 *   <li>业务单号 = paymentNo + "#" + attemptNo（同业务单唯一在途冻结）。</li>
 * </ul>
 */
@Slf4j
@Component
public class AccountFundGatewayDubboAdapter implements AccountFundGateway {

    public static final String PROVIDER_TYPE_ACCOUNT = "ACCOUNT";

    private static final String BUSINESS_TYPE_PAYMENT = "PAYMENT";

    private static final String STAGE_FREEZE = "FREEZE";
    private static final String STAGE_CAPTURE = "CAPTURE";
    private static final String STAGE_REFUND = "REFUND";

    private static final String CAPTURE_SUFFIX = "-CAPTURE";
    private static final String RELEASE_SUFFIX = "-RELEASE";

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private AccountFundRpcService accountFundRpcService;

    private final ObjectMapper objectMapper;

    public AccountFundGatewayDubboAdapter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------
    // 执行：冻结 → 核销
    // ------------------------------------------------------------------

    @Override
    public ProviderExecuteResult execute(ProviderExecuteRequest request) {
        String requestNo = request.getRequestNo();
        String businessNo = request.getPaymentNo() + "#" + request.getAttemptNo();
        Long tenantId = request.getTenantId();

        // ① 冻结：明确失败 = 资金未动（FAILED）；异常 = 结果未知（UNKNOWN，无冻结在途亦按 UNKNOWN 收敛安全）
        FundRpcResult freezeResult = callFreeze(request, requestNo, businessNo);
        if (freezeResult == null) {
            return ProviderExecuteResult.unknown(raw(STAGE_FREEZE, requestNo, businessNo,
                    "freeze rpc exception", null));
        }
        if (!freezeResult.isSuccess()) {
            log.info("[PAY][ACCOUNT] 冻结明确失败 requestNo={} businessNo={} code={} msg={}",
                    requestNo, businessNo, freezeResult.getErrorCode(), freezeResult.getErrorMessage());
            return ProviderExecuteResult.failed(freezeResult.getErrorCode(), freezeResult.getErrorMessage(),
                    raw(STAGE_FREEZE, requestNo, businessNo, freezeResult.getErrorCode(),
                            freezeResult.getErrorMessage()));
        }
        Long accountId = freezeResult.getAccountId();

        // ② 核销：冻结已成功，核销异常/失败都不得解冻（资金在途，结果未知），仅核销确认成功才算支付成功
        FundRpcResult captureResult = callCapture(requestNo, businessNo, tenantId, accountId);
        if (captureResult != null && captureResult.isSuccess()) {
            ProviderExecuteResult result = ProviderExecuteResult.success(
                    requestNo + CAPTURE_SUFFIX, raw(STAGE_CAPTURE, requestNo, businessNo, null, null));
            result.setProviderAccountRef(String.valueOf(accountId));
            return result;
        }
        // 核销明确失败：资金仍冻结未扣减 → 尝试解冻回滚；解冻确认成功才返回明确失败
        if (captureResult != null) {
            FundRpcResult release = callRelease(requestNo, businessNo, tenantId, accountId);
            if (release != null && release.isSuccess()) {
                log.info("[PAY][ACCOUNT] 核销失败已解冻回滚 requestNo={} businessNo={} captureCode={}",
                        requestNo, businessNo, captureResult.getErrorCode());
                ProviderExecuteResult result = ProviderExecuteResult.failed(
                        captureResult.getErrorCode(), captureResult.getErrorMessage(),
                        raw(STAGE_CAPTURE, requestNo, businessNo, captureResult.getErrorCode(),
                                captureResult.getErrorMessage()));
                result.setProviderAccountRef(String.valueOf(accountId));
                return result;
            }
            log.warn("[PAY][ACCOUNT] 核销失败且解冻未确认，保持冻结待收敛 requestNo={} businessNo={} captureCode={} release={}",
                    requestNo, businessNo, captureResult.getErrorCode(),
                    release == null ? "rpc exception" : release.getErrorCode());
        }
        ProviderExecuteResult unknown = ProviderExecuteResult.unknown(raw(STAGE_CAPTURE, requestNo,
                businessNo, captureResult == null ? "capture rpc exception" : captureResult.getErrorCode(),
                captureResult == null ? null : captureResult.getErrorMessage()));
        unknown.setProviderAccountRef(String.valueOf(accountId));
        return unknown;
    }

    // ------------------------------------------------------------------
    // 退款：通道层直接成功（入账由 REFUND_RESULT 事件驱动）
    // ------------------------------------------------------------------

    @Override
    public ProviderRefundResult refund(ProviderRefundRequest request) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("providerType", PROVIDER_TYPE_ACCOUNT);
        raw.put("stage", STAGE_REFUND);
        raw.put("refundNo", request.getRefundNo());
        raw.put("requestNo", request.getRequestNo());
        raw.put("note", "balance refund credited via REFUND_RESULT event");
        log.info("[PAY][ACCOUNT] 余额退款通道确认 requestNo={} refundNo={} amount={}",
                request.getRequestNo(), request.getRefundNo(), request.getAmount());
        return ProviderRefundResult.success(request.getRefundNo(), toJson(raw));
    }

    // ------------------------------------------------------------------
    // 收敛原语：解冻 / 操作查询
    // ------------------------------------------------------------------

    @Override
    public FundRpcResult releaseFreeze(String requestNo, Long tenantId, Long accountId,
                                       String businessType, String businessNo) {
        FundReleaseRpcRequest req = new FundReleaseRpcRequest();
        req.setRequestNo(requestNo);
        req.setTenantId(tenantId);
        req.setAccountId(accountId);
        req.setBusinessType(businessType);
        req.setBusinessNo(businessNo);
        try {
            return accountFundRpcService.releaseFreeze(req);
        } catch (Exception e) {
            log.error("[PAY][ACCOUNT] 解冻 RPC 异常 requestNo={} businessNo={}", requestNo, businessNo, e);
            return FundRpcResult.failed("RPC_EXCEPTION", e.getMessage());
        }
    }

    @Override
    public FundOperationRpcResult queryOperation(String operationType, String requestNo,
                                                 Long tenantId, Long accountId) {
        FundOperationQueryRpcRequest req = new FundOperationQueryRpcRequest();
        req.setTenantId(tenantId);
        req.setAccountId(accountId);
        req.setOperationType(operationType);
        req.setRequestNo(requestNo);
        try {
            return accountFundRpcService.queryOperation(req);
        } catch (Exception e) {
            log.error("[PAY][ACCOUNT] 操作查询 RPC 异常 operationType={} requestNo={}", operationType, requestNo, e);
            return new FundOperationRpcResult();
        }
    }

    // ------------------------------------------------------------------
    // 内部：RPC 封装
    // ------------------------------------------------------------------

    private FundRpcResult callFreeze(ProviderExecuteRequest request, String requestNo, String businessNo) {
        FundFreezeRpcRequest freeze = new FundFreezeRpcRequest();
        freeze.setRequestNo(requestNo);
        freeze.setTenantId(request.getTenantId());
        freeze.setCurrency(request.getCurrency());
        freeze.setAmount(request.getAmount());
        freeze.setBusinessType(BUSINESS_TYPE_PAYMENT);
        freeze.setBusinessNo(businessNo);
        try {
            return accountFundRpcService.freeze(freeze);
        } catch (Exception e) {
            log.error("[PAY][ACCOUNT] 冻结 RPC 异常 requestNo={} businessNo={}", requestNo, businessNo, e);
            return null;
        }
    }

    private FundRpcResult callCapture(String requestNo, String businessNo, Long tenantId, Long accountId) {
        FundCaptureRpcRequest capture = new FundCaptureRpcRequest();
        capture.setRequestNo(requestNo + CAPTURE_SUFFIX);
        capture.setTenantId(tenantId);
        capture.setAccountId(accountId);
        capture.setBusinessType(BUSINESS_TYPE_PAYMENT);
        capture.setBusinessNo(businessNo);
        try {
            return accountFundRpcService.captureFreeze(capture);
        } catch (Exception e) {
            log.error("[PAY][ACCOUNT] 核销 RPC 异常 requestNo={} businessNo={}", requestNo, businessNo, e);
            return null;
        }
    }

    private FundRpcResult callRelease(String requestNo, String businessNo, Long tenantId, Long accountId) {
        FundReleaseRpcRequest release = new FundReleaseRpcRequest();
        release.setRequestNo(requestNo + RELEASE_SUFFIX);
        release.setTenantId(tenantId);
        release.setAccountId(accountId);
        release.setBusinessType(BUSINESS_TYPE_PAYMENT);
        release.setBusinessNo(businessNo);
        try {
            return accountFundRpcService.releaseFreeze(release);
        } catch (Exception e) {
            log.error("[PAY][ACCOUNT] 回滚解冻 RPC 异常 requestNo={} businessNo={}", requestNo, businessNo, e);
            return null;
        }
    }

    private String raw(String stage, String requestNo, String businessNo,
                       String errorCode, String errorMessage) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("providerType", PROVIDER_TYPE_ACCOUNT);
        raw.put("stage", stage);
        raw.put("requestNo", requestNo);
        raw.put("businessNo", businessNo);
        raw.put("errorCode", errorCode);
        raw.put("errorMessage", errorMessage);
        return toJson(raw);
    }

    private String toJson(Map<String, Object> raw) {
        try {
            return objectMapper.writeValueAsString(raw);
        } catch (Exception e) {
            return "{\"providerType\":\"ACCOUNT\",\"serializeError\":\"" + e.getMessage() + "\"}";
        }
    }
}
