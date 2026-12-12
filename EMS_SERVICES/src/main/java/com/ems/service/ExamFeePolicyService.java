package com.ems.service;

import java.util.List;

import com.ems.dto.request.ExamFeePolicyRequest;
import com.ems.dto.response.ExamFeePolicyResponse;
import com.ems.dto.response.ExamFeeQuoteResponse;
import com.ems.enums.CertificationLevel;

public interface ExamFeePolicyService {

    /**
     * What a payment opened now is charged at this level, and whether an offer
     * is the reason. The payment service bills {@code amount()}; the payment
     * screen shows the whole quote.
     */
    ExamFeeQuoteResponse currentFee(CertificationLevel level);

    /** Every level's fee and offer, whether saved or still the built-in fee. */
    List<ExamFeePolicyResponse> listPolicies();

    /** Saves a level's fee and offer. Payments already opened keep the amount they were opened at. */
    ExamFeePolicyResponse updatePolicy(CertificationLevel level, ExamFeePolicyRequest request);
}
