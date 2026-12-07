package cn.wisestar.research.remote.dto;

import java.util.List;

import lombok.Data;

/**
 * 远端分页视图。
 *
 * @param <T> 列表元素类型
 */
@Data
public class RemotePageView<T> {

	private Long total;

	private List<T> list;

	private Integer current;

	private Integer pageSize;

}
