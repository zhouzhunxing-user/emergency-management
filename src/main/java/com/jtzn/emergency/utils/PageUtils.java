package com.jtzn.emergency.utils;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

/**
 * 分页工具类
 */
public class PageUtils {

    /**
     * 创建分页对象
     *
     * @param pageNum  当前页码
     * @param pageSize 每页数量，小于等于 0 时查全部并跳过 count 查询
     * @param <T>      分页数据类型
     * @return 分页对象
     */
    public static <T> IPage<T> createPage(int pageNum, int pageSize) {
        Page<T> page = new Page<>(pageNum, pageSize);
        page.setSearchCount(pageSize > 0);
        return page;
    }

    /**
     * 规范化当前页码
     *
     * @param pageNum 当前页码
     * @return 规范化后的页码
     */
    public static int normalizePageNum(Integer pageNum) {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    /**
     * 规范化每页数量
     *
     * @param pageSize 每页数量
     * @return 规范化后的每页数量
     */
    public static int normalizePageSize(Integer pageSize) {
        return pageSize == null ? 10 : pageSize;
    }
}
