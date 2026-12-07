package vn.aicf.mobile.domain;

/** Cách thanh toán (cột orders.payment_method): tiền mặt, hoặc chuyển khoản qua mã VietQR (app ngân hàng, MoMo, ZaloPay đều quét được). */
public enum PaymentMethod {
    CASH, BANK_TRANSFER
}
