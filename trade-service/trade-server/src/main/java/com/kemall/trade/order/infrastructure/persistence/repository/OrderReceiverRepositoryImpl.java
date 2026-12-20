package com.kemall.trade.order.infrastructure.persistence.repository;

import com.kemall.trade.order.domain.model.OrderReceiver;
import com.kemall.trade.order.domain.repository.OrderReceiverRepository;
import com.kemall.trade.order.infrastructure.persistence.entity.OrderReceiverPO;
import com.kemall.trade.order.infrastructure.persistence.mapper.OrderReceiverMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 订单收货地址快照仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class OrderReceiverRepositoryImpl implements OrderReceiverRepository {

    private final OrderReceiverMapper receiverMapper;

    @Override
    public void save(OrderReceiver receiver) {
        OrderReceiverPO po = new OrderReceiverPO();
        po.setId(receiver.getId());
        po.setTenantId(receiver.getTenantId());
        po.setShopId(receiver.getShopId());
        po.setOrderId(receiver.getOrderId());
        po.setReceiverName(receiver.getReceiverName());
        po.setReceiverPhone(receiver.getReceiverPhone());
        po.setCountry(receiver.getCountry());
        po.setState(receiver.getState());
        po.setCity(receiver.getCity());
        po.setDistrict(receiver.getDistrict());
        po.setAddress(receiver.getAddress());
        po.setPostalCode(receiver.getPostalCode());
        receiverMapper.insert(po);
    }

    @Override
    public Optional<OrderReceiver> findByOrderId(long tenantId, long orderId) {
        return Optional.ofNullable(receiverMapper.selectByOrderId(tenantId, orderId))
                .map(po -> OrderReceiver.restore(po.getId(), po.getTenantId(), po.getShopId(),
                        po.getOrderId(), po.getReceiverName(), po.getReceiverPhone(),
                        po.getCountry(), po.getState(), po.getCity(), po.getDistrict(),
                        po.getAddress(), po.getPostalCode()));
    }
}
