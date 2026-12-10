package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.vo.AipptContentItemVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlinePageVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineSectionVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 将模型生成的内容页与确定性的固定页面、章节过渡页组装为最终演示文稿。
 */
@Component
public class AipptSlideComposer {

	public List<AipptSlideVO> compose(AipptOutlineVO outline, List<AipptSlideVO> generatedContentSlides) {
		if (outline == null || outline.getSections() == null || outline.getSections().isEmpty()) {
			throw new AipptBadRequestException("至少需要一个包含内容页的章节");
		}
		int expectedContentPages = 0;
		for (AipptOutlineSectionVO section : outline.getSections()) {
			if (section == null || section.getPages() == null || section.getPages().isEmpty()) {
				throw new AipptBadRequestException("章节必须至少包含一个内容页");
			}
			expectedContentPages += section.getPages().size();
		}
		if (generatedContentSlides == null || generatedContentSlides.size() != expectedContentPages) {
			throw new AipptBadRequestException("内容页生成结果不完整，无法组装演示文稿");
		}
		List<AipptSlideVO> body = new ArrayList<>();
		int contentIndex = 0;
		for (AipptOutlineSectionVO section : outline.getSections()) {
			body.add(fixed(AipptPageTypeEnum.TRANSITION,
					fit(section.getTitle(), AipptConstants.SLIDE_TITLE_MAX_LENGTH),
					fit(StrUtil.blankToDefault(section.getDescription(), section.getTitle()),
							AipptConstants.SLIDE_ITEM_TEXT_MAX_LENGTH),
					null));
			for (AipptOutlinePageVO page : section.getPages()) {
				AipptSlideVO generated = generatedContentSlides.get(contentIndex++);
				if (generated == null || generated.getItems() == null || generated.getItems().isEmpty()) {
					throw new AipptBadRequestException("第 " + contentIndex + " 个内容页为空，无法组装演示文稿");
				}
				AipptSlideVO content = fixed(AipptPageTypeEnum.CONTENT,
						fit(page.getTitle(), AipptConstants.SLIDE_TITLE_MAX_LENGTH), null, generated.getItems());
				content.setVisual(generated.getVisual());
				body.add(content);
			}
		}
		if (body.isEmpty()) {
			throw new AipptBadRequestException("至少需要一个有效内容页");
		}

		List<AipptSlideVO> result = new ArrayList<>();
		result.add(fixed(AipptPageTypeEnum.COVER,
				fit(outline.getTitle(), AipptConstants.SLIDE_TITLE_MAX_LENGTH),
				fit(StrUtil.blankToDefault(outline.getCoverSubtitle(), outline.getTitle()),
						AipptConstants.SLIDE_ITEM_TEXT_MAX_LENGTH),
				null));
		result.addAll(contentsSlides(outline.getSections()));
		result.addAll(body);
		result.add(fixed(AipptPageTypeEnum.END,
				fit(outline.getEndText(), AipptConstants.SLIDE_TITLE_MAX_LENGTH), null, null));
		for (int index = 0; index < result.size(); index++) {
			result.get(index).setIndex(index + 1);
		}
		return result;
	}

	private List<AipptSlideVO> contentsSlides(List<AipptOutlineSectionVO> sections) {
		List<AipptSlideVO> slides = new ArrayList<>();
		for (int start = 0; start < sections.size(); start += AipptConstants.CONTENTS_ITEMS_MAX_COUNT) {
			int end = Math.min(start + AipptConstants.CONTENTS_ITEMS_MAX_COUNT, sections.size());
			String title = start == 0 ? "目录" : "目录（续）";
			slides.add(fixed(AipptPageTypeEnum.CONTENTS, title, null,
					contentsItems(sections.subList(start, end))));
		}
		return slides;
	}

	private List<AipptContentItemVO> contentsItems(List<AipptOutlineSectionVO> sections) {
		List<AipptContentItemVO> items = new ArrayList<>();
		for (AipptOutlineSectionVO section : sections) {
			AipptContentItemVO item = new AipptContentItemVO();
			item.setTitle(fit(section.getTitle(), AipptConstants.SLIDE_ITEM_TITLE_MAX_LENGTH));
			item.setText(fit(StrUtil.blankToDefault(section.getDescription(), section.getTitle()),
					AipptConstants.CONTENTS_ITEM_TEXT_MAX_LENGTH));
			items.add(item);
		}
		return items;
	}

	private AipptSlideVO fixed(AipptPageTypeEnum type, String title, String text, List<AipptContentItemVO> items) {
		AipptSlideVO slide = new AipptSlideVO();
		slide.setType(type);
		slide.setTitle(title);
		slide.setText(text);
		slide.setItems(items);
		return slide;
	}

	private String fit(String value, int maximum) {
		String text = StrUtil.trim(value);
		return text == null || text.length() <= maximum ? text : StrUtil.sub(text, 0, maximum);
	}

}
