package com.example.framework.file.client.impl;

import com.example.framework.file.client.RemoteStorageClient;
import org.springframework.stereotype.Component;

import java.io.InputStream;

/**
 * 未配置 OSS/MinIO 等实现时的占位客户端，拒绝执行以防止误报同步成功。
 */
@Component
public class DefaultRemoteStorageClient implements RemoteStorageClient {

    @Override
    public String upload(String filePath, InputStream inputStream) {
        throw new IllegalStateException("尚未配置远程存储实现，不能上传远程文件");
    }

    @Override
    public InputStream download(String filePath) {
        throw new IllegalStateException("尚未配置远程存储实现，不能下载远程文件");
    }

    @Override
    public void delete(String filePath) {
        throw new IllegalStateException("尚未配置远程存储实现，不能删除远程文件");
    }
}
