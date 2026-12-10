package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiSwitchNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SwitchNodeCmpZeroMatchTests {

    @Test
    void nullOrUnknownResultActivatesNoBranch() throws Exception {
        AiSwitchNode.Case item = new AiSwitchNode.Case();
        item.setValue("known");

        assertTrue(SwitchNodeCmp.normalizeResults(null).isEmpty());
        assertTrue(SwitchNodeCmp.findMatchingCaseIndexes(List.of(item), List.of("unknown")).isEmpty());
    }

}
