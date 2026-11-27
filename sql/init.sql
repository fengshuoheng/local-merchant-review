-- 黑马点评（hm-dianping）初始化脚本
-- MySQL 8.0 / utf8mb4，字段与 com.hmdp.entity 下实体保持一致
-- docker compose 启动时会自动执行本文件

CREATE DATABASE IF NOT EXISTS `hmdp`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
USE `hmdp`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- 商铺类型
-- ----------------------------
DROP TABLE IF EXISTS `tb_shop_type`;
CREATE TABLE `tb_shop_type` (
    `id`          bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        varchar(32)     NOT NULL COMMENT '类型名称',
    `icon`        varchar(255)             DEFAULT NULL COMMENT '图标',
    `sort`        int                      DEFAULT NULL COMMENT '排序',
    `create_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '商铺类型';

INSERT INTO `tb_shop_type` (`id`, `name`, `icon`, `sort`) VALUES
(1, '美食', '/types/ms.png', 1),
(2, '娱乐', '/types/yl.png', 2),
(3, '民宿', '/types/ms2.png', 3),
(4, '丽人', '/types/lr.png', 4),
(5, '运动', '/types/yd.png', 5),
(6, '学习', '/types/xx.png', 6),
(7, '生活服务', '/types/sh.png', 7),
(8, '亲子', '/types/qz.png', 8),
(9, '酒吧', '/types/jb.png', 9),
(10, '购物', '/types/gw.png', 10);

-- ----------------------------
-- 商铺
-- ----------------------------
DROP TABLE IF EXISTS `tb_shop`;
CREATE TABLE `tb_shop` (
    `id`          bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        varchar(128)    NOT NULL COMMENT '商铺名称',
    `type_id`     bigint UNSIGNED NOT NULL COMMENT '商铺类型 id',
    `images`      varchar(1024)            DEFAULT NULL COMMENT '商铺图片，多张以逗号分隔',
    `area`        varchar(128)             DEFAULT NULL COMMENT '商圈',
    `address`     varchar(255)             DEFAULT NULL COMMENT '地址',
    `x`           double                   DEFAULT NULL COMMENT '经度',
    `y`           double                   DEFAULT NULL COMMENT '纬度',
    `avg_price`   bigint UNSIGNED          DEFAULT 0 COMMENT '人均价格',
    `sold`        int UNSIGNED             DEFAULT 0 COMMENT '销量',
    `comments`    int UNSIGNED             DEFAULT 0 COMMENT '评论数',
    `score`       int UNSIGNED             DEFAULT 0 COMMENT '评分，1~5 分乘 10 保存',
    `open_hours`  varchar(64)              DEFAULT NULL COMMENT '营业时间',
    `create_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_type_id` (`type_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '商铺';

INSERT INTO `tb_shop` (`id`, `name`, `type_id`, `images`, `area`, `address`, `x`, `y`, `avg_price`, `sold`, `comments`, `score`, `open_hours`) VALUES
(1, '江南小馆（湖滨店）', 1, '/imgs/shop/1.jpg', '湖滨', '杭州市上城区延安路 188 号', 120.164, 30.256, 88, 1200, 356, 47, '10:00-22:00'),
(2, '巷子里·杭帮菜', 1, '/imgs/shop/2.jpg', '武林', '杭州市拱墅区体育场路 66 号', 120.169, 30.273, 65, 860, 210, 46, '11:00-21:30'),
(3, '猫咖·午后时光', 2, '/imgs/shop/3.jpg', '湖滨', '杭州市上城区平海路 20 号', 120.162, 30.258, 45, 320, 98, 45, '12:00-22:00'),
(4, '西湖边·民宿', 3, '/imgs/shop/4.jpg', '西湖', '杭州市西湖区北山街 9 号', 120.145, 30.259, 320, 120, 64, 48, '全天'),
(5, '轻氧健身工作室', 5, '/imgs/shop/5.jpg', '钱江新城', '杭州市上城区富春路 701 号', 120.212, 30.246, 99, 210, 37, 44, '09:00-23:00'),
(6, '拾光书店', 6, '/imgs/shop/6.jpg', '滨江', '杭州市滨江区江南大道 228 号', 120.211, 30.208, 30, 150, 28, 46, '10:00-21:00'),
(7, '萌宝亲子乐园', 8, '/imgs/shop/7.jpg', '城西', '杭州市西湖区文一西路 88 号', 120.105, 30.287, 120, 430, 156, 45, '09:30-20:30'),
(8, '微醺小酒馆', 9, '/imgs/shop/8.jpg', '湖滨', '杭州市上城区南山路 147 号', 120.155, 30.250, 110, 260, 74, 46, '18:00-02:00'),
(9, '江南小馆（滨江店）', 1, '/imgs/shop/9.jpg', '滨江', '杭州市滨江区江晖路 177 号', 120.207, 30.211, 85, 640, 180, 46, '10:00-21:30'),
(10, '白日梦生活馆', 7, '/imgs/shop/10.jpg', '武林', '杭州市拱墅区莫干山路 55 号', 120.156, 30.281, 60, 180, 41, 44, '10:00-20:00');

-- ----------------------------
-- 用户
-- ----------------------------
DROP TABLE IF EXISTS `tb_user`;
CREATE TABLE `tb_user` (
    `id`          bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `phone`       varchar(11)     NOT NULL COMMENT '手机号码',
    `password`    varchar(128)    NOT NULL DEFAULT '' COMMENT '密码，加密存储',
    `nick_name`   varchar(32)     NOT NULL COMMENT '昵称',
    `icon`        varchar(255)    NOT NULL DEFAULT '' COMMENT '用户头像',
    `create_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_phone` (`phone`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户';

INSERT INTO `tb_user` (`id`, `phone`, `password`, `nick_name`, `icon`) VALUES
(1, '13800000001', '', '爱吃的小满', '/imgs/icons/1.png'),
(2, '13800000002', '', '周末探店王', '/imgs/icons/2.png'),
(3, '13800000003', '', '带娃的橙子', '/imgs/icons/3.png');

-- ----------------------------
-- 用户详情
-- ----------------------------
DROP TABLE IF EXISTS `tb_user_info`;
CREATE TABLE `tb_user_info` (
    `user_id`     bigint UNSIGNED NOT NULL COMMENT '主键，用户 id',
    `city`        varchar(64)              DEFAULT NULL COMMENT '城市',
    `introduce`   varchar(128)             DEFAULT NULL COMMENT '个人介绍',
    `fans`        int                      DEFAULT 0 COMMENT '粉丝数',
    `followee`    int                      DEFAULT 0 COMMENT '关注数',
    `gender`      tinyint(1)               DEFAULT 0 COMMENT '性别，0 男 1 女',
    `birthday`    date                     DEFAULT NULL COMMENT '生日',
    `credits`     int                      DEFAULT 0 COMMENT '积分',
    `level`       tinyint                  DEFAULT 0 COMMENT '会员级别 0~9',
    `create_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户详情';

INSERT INTO `tb_user_info` (`user_id`, `city`, `introduce`, `fans`, `followee`, `gender`, `birthday`, `credits`, `level`) VALUES
(1, '杭州', '认真吃饭，认真生活', 128, 46, 0, '1996-05-20', 320, 2),
(2, '杭州', '每周解锁一家新店', 76, 88, 1, '1998-09-11', 210, 1),
(3, '杭州', '带娃吃喝玩乐', 33, 21, 1, '1992-02-14', 96, 0);

-- ----------------------------
-- 探店笔记
-- ----------------------------
DROP TABLE IF EXISTS `tb_blog`;
CREATE TABLE `tb_blog` (
    `id`          bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `shop_id`     bigint UNSIGNED NOT NULL COMMENT '商户 id',
    `user_id`     bigint UNSIGNED NOT NULL COMMENT '用户 id',
    `title`       varchar(255)    NOT NULL COMMENT '标题',
    `images`      varchar(2048)   NOT NULL COMMENT '探店照片，多张以逗号分隔',
    `content`     varchar(2048)   NOT NULL COMMENT '探店文字描述',
    `liked`       int UNSIGNED             DEFAULT 0 COMMENT '点赞数',
    `comments`    int UNSIGNED             DEFAULT 0 COMMENT '评论数',
    `create_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_shop_id` (`shop_id`),
    KEY `idx_user_id` (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '探店笔记';

INSERT INTO `tb_blog` (`id`, `shop_id`, `user_id`, `title`, `images`, `content`, `liked`, `comments`) VALUES
(1, 1, 1, '湖滨这家杭帮菜，环境和味道都在线',
 '/imgs/blogs/1/1.jpg,/imgs/blogs/1/2.jpg',
 '周末和朋友来湖滨逛街，顺便打卡了江南小馆。店里是江南园林风格，木质隔断加暖光，坐着很舒服。点了龙井虾仁、东坡肉、宋嫂鱼羹和一份时蔬。龙井虾仁很清爽，虾仁弹牙，茶香不抢味；东坡肉肥而不腻，配米饭刚好；宋嫂鱼羹酸度适中，开胃。人均 90 左右，在湖滨这个位置算合理。服务员会主动添茶，换骨碟也及时。唯一不足是周末晚市要排队，建议提前取号。',
 128, 12),
(2, 1, 2, '人均 80 的宝藏小馆，龙井虾仁必点',
 '/imgs/blogs/2/1.jpg',
 '第二次来了，还是很稳。两个人点了三个菜一个小吃，结账 160 出头。推荐龙井虾仁和片儿川，虾仁个头不大但很新鲜，片儿川汤头鲜。环境偏安静，适合聊天，不适合特别吵闹的聚会。工作日中午人少，上菜大概十分钟。停车不太方便，建议地铁过来。',
 96, 8),
(3, 1, 3, '带爸妈来吃，服务很贴心',
 '/imgs/blogs/3/1.jpg',
 '爸妈不太能吃辣，店员推荐了清淡的菜，还帮忙把东坡肉切小份。整体口味偏正宗杭帮菜，稍微偏甜，外地朋友可能要适应一下。人均 100 出头，性价比中等偏上。店里有无障碍通道，带老人来比较友好。',
 45, 3),
(4, 2, 1, '巷子里的杭帮菜，工作日午市很划算',
 '/imgs/blogs/4/1.jpg',
 '公司附近的宝藏小店，午市套餐 39 元有一荤一素一汤，米饭管够。味道家常，油不大。环境一般，桌子有点挤，胜在便宜和快。适合上班族解决午饭，不适合请客。',
 67, 5);

-- ----------------------------
-- 笔记评论
-- ----------------------------
DROP TABLE IF EXISTS `tb_blog_comments`;
CREATE TABLE `tb_blog_comments` (
    `id`          bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`     bigint UNSIGNED NOT NULL COMMENT '用户 id',
    `blog_id`     bigint UNSIGNED NOT NULL COMMENT '笔记 id',
    `parent_id`   bigint UNSIGNED NOT NULL DEFAULT 0 COMMENT '关联的一级评论 id，一级评论为 0',
    `answer_id`   bigint UNSIGNED NOT NULL DEFAULT 0 COMMENT '回复的评论 id',
    `content`     varchar(255)    NOT NULL COMMENT '回复内容',
    `liked`       int UNSIGNED             DEFAULT 0 COMMENT '点赞数',
    `status`      tinyint(1)               DEFAULT 0 COMMENT '状态，0 正常，1 被举报，2 禁止查看',
    `create_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_blog_id` (`blog_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '笔记评论';

INSERT INTO `tb_blog_comments` (`id`, `user_id`, `blog_id`, `parent_id`, `answer_id`, `content`, `liked`, `status`) VALUES
(1, 2, 1, 0, 0, '龙井虾仁确实不错，上次去也点了', 6, 0),
(2, 1, 1, 1, 0, '对，记得趁热吃', 2, 0),
(3, 3, 2, 0, 0, '停车确实麻烦，地铁更方便', 1, 0);

-- ----------------------------
-- 关注
-- ----------------------------
DROP TABLE IF EXISTS `tb_follow`;
CREATE TABLE `tb_follow` (
    `id`             bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`        bigint UNSIGNED NOT NULL COMMENT '用户 id',
    `follow_user_id` bigint UNSIGNED NOT NULL COMMENT '被关注的用户 id',
    `create_time`    timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_follow` (`user_id`, `follow_user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '关注';

INSERT INTO `tb_follow` (`user_id`, `follow_user_id`) VALUES
(1, 2),
(1, 3),
(2, 3);

-- ----------------------------
-- 优惠券
-- ----------------------------
DROP TABLE IF EXISTS `tb_voucher`;
CREATE TABLE `tb_voucher` (
    `id`           bigint UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `shop_id`      bigint UNSIGNED          DEFAULT NULL COMMENT '商铺 id',
    `title`        varchar(255)    NOT NULL COMMENT '代金券标题',
    `sub_title`    varchar(255)             DEFAULT NULL COMMENT '副标题',
    `rules`        varchar(1024)            DEFAULT NULL COMMENT '使用规则',
    `pay_value`    bigint UNSIGNED NOT NULL COMMENT '支付金额，单位分',
    `actual_value` bigint UNSIGNED NOT NULL COMMENT '抵扣金额，单位分',
    `type`         int             NOT NULL DEFAULT 0 COMMENT '类型，0 普通券，1 秒杀券',
    `status`       int             NOT NULL DEFAULT 1 COMMENT '状态，1 上架，2 下架，3 过期',
    `create_time`  timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_shop_id` (`shop_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '优惠券';

INSERT INTO `tb_voucher` (`id`, `shop_id`, `title`, `sub_title`, `rules`, `pay_value`, `actual_value`, `type`, `status`) VALUES
(1, 1, '50 元代金券', '全场通用', '满 100 元可用，不可与其他优惠叠加', 4500, 5000, 0, 1),
(2, 1, '1 元秒杀 20 元代金券', '限时秒杀', '满 60 元可用，每人限购 1 张', 100, 2000, 1, 1);

-- ----------------------------
-- 秒杀优惠券
-- ----------------------------
DROP TABLE IF EXISTS `tb_seckill_voucher`;
CREATE TABLE `tb_seckill_voucher` (
    `voucher_id`  bigint UNSIGNED NOT NULL COMMENT '关联的优惠券 id',
    `stock`       int             NOT NULL DEFAULT 0 COMMENT '库存',
    `create_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `begin_time`  timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生效时间',
    `end_time`    timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '失效时间',
    `update_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`voucher_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '秒杀优惠券';

INSERT INTO `tb_seckill_voucher` (`voucher_id`, `stock`, `begin_time`, `end_time`) VALUES
(2, 100, '2024-01-01 00:00:00', '2030-01-01 00:00:00');

-- ----------------------------
-- 优惠券订单
-- ----------------------------
DROP TABLE IF EXISTS `tb_voucher_order`;
CREATE TABLE `tb_voucher_order` (
    `id`          bigint UNSIGNED NOT NULL COMMENT '主键，雪花 id',
    `user_id`     bigint UNSIGNED NOT NULL COMMENT '下单用户 id',
    `voucher_id`  bigint UNSIGNED NOT NULL COMMENT '优惠券 id',
    `pay_type`    int                      DEFAULT NULL COMMENT '支付方式，1 余额，2 支付宝，3 微信',
    `status`      int                      DEFAULT NULL COMMENT '状态，1 未支付，2 已支付，3 已核销，4 已取消，5 退款中，6 已退款',
    `create_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
    `pay_time`    timestamp                DEFAULT NULL COMMENT '支付时间',
    `use_time`    timestamp                DEFAULT NULL COMMENT '核销时间',
    `refund_time` timestamp                DEFAULT NULL COMMENT '退款时间',
    `update_time` timestamp       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_voucher_id` (`voucher_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '优惠券订单';

SET FOREIGN_KEY_CHECKS = 1;
