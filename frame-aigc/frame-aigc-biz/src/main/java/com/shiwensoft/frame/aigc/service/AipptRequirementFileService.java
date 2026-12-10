package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.dto.AipptRequirementFileParseDTO;
import com.shiwensoft.frame.aigc.vo.AipptRequirementFileVO;

public interface AipptRequirementFileService {

	AipptRequirementFileVO parse(AipptRequirementFileParseDTO dto);

}
