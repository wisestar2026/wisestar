package cn.wisestar.server.service;

import cn.wisestar.server.core.common.PaginationResponse;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudAdminView;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudQuery;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudSaveRequest;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudView;

import java.util.List;

/**
 * 英语课文跟读服务（按单元读取课本篇章与逐句译文）。
 *
 * @author wisestar
 * @date 2026/10/19
 */
public interface EnglishReadAloudService {

	/**
	 * 读取单元课文跟读篇章。
	 *
	 * @param version 教材版本
	 * @param grade   年级
	 * @param term    册别
	 * @param unit    单元
	 * @return 按 sort 升序的篇章列表
	 */
	List<EnglishReadAloudView> getPassages(String version, String grade, String term, String unit);

	/**
	 * 后台分页查询课文跟读篇章（不含学员端 TTS 预热）。
	 */
	PaginationResponse<EnglishReadAloudAdminView> listPassages(EnglishReadAloudQuery query);

	/**
	 * 后台查看单篇课文详情。
	 */
	EnglishReadAloudAdminView getPassage(String id);

	/**
	 * 后台新增/更新课文，content 为逐句 JSON 数组。
	 */
	EnglishReadAloudAdminView savePassage(EnglishReadAloudSaveRequest request);

	/**
	 * 后台逻辑删除课文。
	 */
	void deletePassage(String id);

}
