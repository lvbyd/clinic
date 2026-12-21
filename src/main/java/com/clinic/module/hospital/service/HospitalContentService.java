package com.clinic.module.hospital.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.hospital.dto.AnnouncementDTO;
import com.clinic.module.hospital.dto.AnnouncementVO;
import com.clinic.module.hospital.dto.HospitalInfoDTO;
import com.clinic.module.hospital.dto.HospitalPortalVO;
import com.clinic.module.hospital.entity.HospitalAnnouncement;
import com.clinic.module.hospital.entity.HospitalInfo;
import com.clinic.module.hospital.mapper.HospitalAnnouncementMapper;
import com.clinic.module.hospital.mapper.HospitalInfoMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class HospitalContentService {

    private static final long DEFAULT_INFO_ID = 1L;
    private static final DateTimeFormatter CODE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final HospitalInfoMapper infoMapper;
    private final HospitalAnnouncementMapper announcementMapper;

    public HospitalContentService(HospitalInfoMapper infoMapper,
                                  HospitalAnnouncementMapper announcementMapper) {
        this.infoMapper = infoMapper;
        this.announcementMapper = announcementMapper;
    }

    public HospitalPortalVO portal() {
        LocalDateTime now = LocalDateTime.now();
        var query = Wrappers.<HospitalAnnouncement>lambdaQuery()
                .eq(HospitalAnnouncement::getPublishStatus, 2)
                .and(q -> q.isNull(HospitalAnnouncement::getExpireTime)
                        .or().gt(HospitalAnnouncement::getExpireTime, now))
                .orderByDesc(HospitalAnnouncement::getIsTop)
                .orderByDesc(HospitalAnnouncement::getPublishTime)
                .orderByDesc(HospitalAnnouncement::getId);
        return new HospitalPortalVO(info(), announcementMapper.selectList(query).stream()
                .map(this::toAnnouncementVO).toList());
    }

    public HospitalInfoDTO info() {
        HospitalInfo info = infoMapper.selectById(DEFAULT_INFO_ID);
        if (info == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "医院介绍尚未配置");
        }
        return toInfoDTO(info);
    }

    @Transactional
    public void updateInfo(HospitalInfoDTO dto) {
        requireInfo();
        infoMapper.update(null, Wrappers.<HospitalInfo>lambdaUpdate()
                .eq(HospitalInfo::getId, DEFAULT_INFO_ID)
                .set(HospitalInfo::getHospitalName, dto.hospitalName().trim())
                .set(HospitalInfo::getSubtitle, blankToNull(dto.subtitle()))
                .set(HospitalInfo::getLevelName, blankToNull(dto.levelName()))
                .set(HospitalInfo::getAddress, blankToNull(dto.address()))
                .set(HospitalInfo::getPhone, blankToNull(dto.phone()))
                .set(HospitalInfo::getEmergencyPhone, blankToNull(dto.emergencyPhone()))
                .set(HospitalInfo::getServiceHours, blankToNull(dto.serviceHours()))
                .set(HospitalInfo::getRegistrationHours, blankToNull(dto.registrationHours()))
                .set(HospitalInfo::getIntroduction, blankToNull(dto.introduction()))
                .set(HospitalInfo::getFeatures, blankToNull(dto.features()))
                .set(HospitalInfo::getTransport, blankToNull(dto.transport()))
                .set(HospitalInfo::getUpdateTime, LocalDateTime.now()));
    }

    public IPage<AnnouncementVO> page(long page, long size, Integer publishStatus, String keyword) {
        var query = Wrappers.<HospitalAnnouncement>lambdaQuery();
        if (publishStatus != null) {
            query.eq(HospitalAnnouncement::getPublishStatus, publishStatus);
        }
        if (StringUtils.hasText(keyword)) {
            query.and(q -> q.like(HospitalAnnouncement::getTitle, keyword)
                    .or().like(HospitalAnnouncement::getCategory, keyword)
                    .or().like(HospitalAnnouncement::getSummary, keyword));
        }
        query.orderByDesc(HospitalAnnouncement::getIsTop)
                .orderByDesc(HospitalAnnouncement::getPublishTime)
                .orderByDesc(HospitalAnnouncement::getId);
        return announcementMapper.selectPage(new Page<>(page, size), query)
                .convert(this::toAnnouncementVO);
    }

    @Transactional
    public Long createAnnouncement(AnnouncementDTO dto, String operator) {
        validateExpireTime(dto);
        HospitalAnnouncement entity = new HospitalAnnouncement();
        entity.setNoticeCode(nextNoticeCode());
        apply(entity, dto);
        entity.setPublishTime(dto.publishStatus() == 2 ? LocalDateTime.now() : null);
        entity.setCreateBy(StringUtils.hasText(operator) ? operator : "admin");
        announcementMapper.insert(entity);
        announcementMapper.update(null, Wrappers.<HospitalAnnouncement>lambdaUpdate()
                .eq(HospitalAnnouncement::getId, entity.getId())
                .set(HospitalAnnouncement::getCover, defaultCover(dto.category(), entity.getId())));
        return entity.getId();
    }

    @Transactional
    public void updateAnnouncement(Long id, AnnouncementDTO dto) {
        validateExpireTime(dto);
        HospitalAnnouncement existing = requireAnnouncement(id);
        LocalDateTime publishTime = existing.getPublishTime();
        if (dto.publishStatus() == 2 && (existing.getPublishStatus() == null
                || existing.getPublishStatus() != 2 || publishTime == null)) {
            publishTime = LocalDateTime.now();
        }
        announcementMapper.update(null, Wrappers.<HospitalAnnouncement>lambdaUpdate()
                .eq(HospitalAnnouncement::getId, id)
                .set(HospitalAnnouncement::getTitle, dto.title().trim())
                .set(HospitalAnnouncement::getCategory, dto.category().trim())
                .set(HospitalAnnouncement::getSummary, blankToNull(dto.summary()))
                .set(HospitalAnnouncement::getContent, dto.content().trim())
                .set(HospitalAnnouncement::getCover, StringUtils.hasText(existing.getCover())
                        ? existing.getCover() : defaultCover(dto.category(), id))
                .set(HospitalAnnouncement::getIsTop, dto.isTop())
                .set(HospitalAnnouncement::getPublishStatus, dto.publishStatus())
                .set(HospitalAnnouncement::getPublishTime, publishTime)
                .set(HospitalAnnouncement::getExpireTime, dto.expireTime())
                .set(HospitalAnnouncement::getUpdateTime, LocalDateTime.now()));
    }

    @Transactional
    public void deleteAnnouncement(Long id) {
        requireAnnouncement(id);
        announcementMapper.deleteById(id);
    }

    private void apply(HospitalAnnouncement entity, AnnouncementDTO dto) {
        entity.setTitle(dto.title().trim());
        entity.setCategory(dto.category().trim());
        entity.setSummary(blankToNull(dto.summary()));
        entity.setContent(dto.content().trim());
        entity.setIsTop(dto.isTop());
        entity.setPublishStatus(dto.publishStatus());
        entity.setExpireTime(dto.expireTime());
        entity.setDeleted(0);
    }

    private void validateExpireTime(AnnouncementDTO dto) {
        if (dto.expireTime() != null && dto.expireTime().isBefore(LocalDateTime.now())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "公告失效时间不能早于当前时间");
        }
    }

    private HospitalInfo requireInfo() {
        HospitalInfo info = infoMapper.selectById(DEFAULT_INFO_ID);
        if (info == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "医院基础信息不存在");
        }
        return info;
    }

    private HospitalAnnouncement requireAnnouncement(Long id) {
        HospitalAnnouncement entity = announcementMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "医院公告不存在");
        }
        return entity;
    }

    private String nextNoticeCode() {
        return "HN" + LocalDateTime.now().format(CODE_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private HospitalInfoDTO toInfoDTO(HospitalInfo i) {
        return new HospitalInfoDTO(i.getHospitalName(), i.getSubtitle(), i.getLevelName(),
                i.getAddress(), i.getPhone(), i.getEmergencyPhone(), i.getServiceHours(),
                i.getRegistrationHours(), i.getIntroduction(), i.getFeatures(), i.getTransport());
    }

    private AnnouncementVO toAnnouncementVO(HospitalAnnouncement a) {
        return new AnnouncementVO(a.getId(), a.getNoticeCode(), a.getTitle(), a.getCategory(),
                a.getSummary(), a.getContent(), a.getCover(), a.getIsTop(), a.getPublishStatus(),
                a.getPublishTime(), a.getExpireTime(), a.getUpdateTime());
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String defaultCover(String category, Long id) {
        String[] pool = switch (StringUtils.hasText(category) ? category.trim() : "") {
            case "就医服务" -> new String[]{"cover-booking.webp", "cover-checkin.webp", "cover-pharmacy.webp"};
            case "门诊公告", "医院公告" -> new String[]{"cover-hours.webp", "cover-holiday.webp", "cover-suspension.webp"};
            case "便民服务" -> new String[]{"cover-insurance.webp", "cover-report.webp", "cover-followup.webp"};
            default -> new String[]{
                    "article-chronic.webp", "article-vaccine.webp",
                    "article-diet.webp", "article-exercise.webp"
            };
        };
        long base = id == null ? 0 : Math.floorMod(id, pool.length);
        return pool[(int) base];
    }
}
