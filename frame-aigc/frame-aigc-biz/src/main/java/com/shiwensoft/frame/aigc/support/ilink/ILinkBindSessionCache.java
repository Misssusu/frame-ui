package com.shiwensoft.frame.aigc.support.ilink;

import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.common.data.cache.RedisUtils;
import org.springframework.stereotype.Component;

/**
 * iLink 待扫码绑定会话缓存。
 *
 * @author frame
 * @date 2026/06/17
 */
@Component
public class ILinkBindSessionCache {

    private static final String KEY_PREFIX = "frame:aigc:ilink:bind-session:";

    private static final String ID_KEY_PREFIX = KEY_PREFIX + "id:";

    private static final String SCENE_KEY_PREFIX = KEY_PREFIX + "scene:";

    public void save(AiIlinkUserBindEntity bind, long ttlSeconds) {
        if (bind == null || bind.getId() == null || bind.getBindScene() == null) {
            return;
        }
        RedisUtils.set(idKey(bind.getId()), bind, ttlSeconds);
        RedisUtils.set(sceneKey(bind.getBindScene()), bind, ttlSeconds);
    }

    public AiIlinkUserBindEntity getById(Long id) {
        if (id == null) {
            return null;
        }
        return RedisUtils.get(idKey(id));
    }

    public AiIlinkUserBindEntity getByScene(String scene) {
        if (scene == null) {
            return null;
        }
        return RedisUtils.get(sceneKey(scene));
    }

    public void delete(AiIlinkUserBindEntity bind) {
        if (bind == null) {
            return;
        }
        if (bind.getId() != null) {
            RedisUtils.delete(idKey(bind.getId()));
        }
        if (bind.getBindScene() != null) {
            RedisUtils.delete(sceneKey(bind.getBindScene()));
        }
    }

    private String idKey(Long id) {
        return ID_KEY_PREFIX + id;
    }

    private String sceneKey(String scene) {
        return SCENE_KEY_PREFIX + scene;
    }

}
