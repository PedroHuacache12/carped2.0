package com.carped.inventory.asset.service;

import com.carped.inventory.asset.dto.LabelRequest;
import com.carped.inventory.asset.dto.LabelTemplateResponse;
import java.util.List;

public interface LabelService {
    List<LabelTemplateResponse> templates();
    byte[] pdf(LabelRequest request);
    byte[] locationPdf(com.carped.inventory.asset.dto.LocationLabelRequest request);
}
