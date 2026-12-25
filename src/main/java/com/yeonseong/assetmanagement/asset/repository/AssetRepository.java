package com.yeonseong.assetmanagement.asset.repository;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;

public interface AssetRepository extends JpaRepository<Asset, Long>, JpaSpecificationExecutor<Asset> {

    List<Asset> findByAssetTagIn(Collection<String> assetTags);

    List<Asset> findBySerialNoIn(Collection<String> serialNos);

    boolean existsByAssetTag(String assetTag);

    boolean existsBySerialNo(String serialNo);

    boolean existsByAssetTagAndIdNot(String assetTag, Long id);

    boolean existsBySerialNoAndIdNot(String serialNo, Long id);
}
