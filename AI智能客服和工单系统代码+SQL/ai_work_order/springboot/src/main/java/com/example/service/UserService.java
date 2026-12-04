package com.example.service;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.BCrypt;
import com.example.common.Constants;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.User;
import com.example.exception.CustomException;
import com.example.mapper.UserMapper;
import com.example.utils.TokenUtils;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 业务层方法
 */
@Service
public class UserService {

    @Resource
    private UserMapper userMapper;

    public void add(User user) {
        // 登录账号是注册和后台新增用户的业务标识，空值不能进入 user 表。
        if (user == null || StrUtil.isBlank(user.getUsername())) {
            throw new CustomException(ResultCodeEnum.PARAM_LOST_ERROR);
        }
        // 按 username 查询 user 表，注册和新增都必须保证账号不存在。
        User dbUser = userMapper.selectByUsername(user.getUsername());
        // 查到同名记录时返回账号已存在的业务异常。
        if (ObjectUtil.isNotNull(dbUser)) {
            throw new CustomException(ResultCodeEnum.USER_EXIST_ERROR);
        }
        // 后台新增未填写密码时使用统一默认密码，自助注册通常会携带密码。
        if (ObjectUtil.isEmpty(user.getPassword())) {
            user.setPassword(Constants.USER_DEFAULT_PASSWORD);
        }
        // 注册、后台新增和修改密码共用 6 到 64 位服务端规则。
        validatePassword(user.getPassword());
        // user.password 只保存 BCrypt 摘要，不保存页面提交的原始密码。
        user.setPassword(BCrypt.hashpw(user.getPassword(), BCrypt.gensalt()));
        // 注册页没有姓名输入框，因此使用账号作为初始姓名。
        if (ObjectUtil.isEmpty(user.getName())) {
            user.setName(user.getUsername());
        }
        // 未指定角色的新增请求同样按普通客户处理。
        if (StrUtil.isBlank(user.getRole())) {
            user.setRole("USER");
        }
        // 动态 insert 把非空字段写入 user 表。
        userMapper.insert(user);
    }

    public void updateById(User user) {
        // 请求必须携带要编辑的用户 ID
        if (user == null || user.getId() == null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "请选择用户");
        }
        // 从令牌取得当前登录用户
        User currentUser = TokenUtils.getCurrentUser();
        if (currentUser == null) {
            throw new CustomException(ResultCodeEnum.USER_NOT_LOGIN);
        }
        // 普通客户只能修改自己的姓名、头像、电话和邮箱
        if (!"ADMIN".equals(currentUser.getRole())) {
            if (!currentUser.getId().equals(user.getId())) {
                throw new CustomException(ResultCodeEnum.NO_AUTH_ERROR);
            }
            User profile = new User();
            profile.setId(currentUser.getId());
            profile.setName(user.getName());
            profile.setAvatar(user.getAvatar());
            profile.setPhone(user.getPhone());
            profile.setEmail(user.getEmail());
            userMapper.updateById(profile);
            return;
        }
        // 管理员资料编辑不承担改密职责，防止列表数据覆盖密码
        user.setPassword(null);
        userMapper.updateById(user);
    }

    public void deleteById(Integer id) {
        // 根据主键删除用户
        userMapper.deleteById(id);
    }

    public void deleteBatch(List<Integer> ids) {
        // 批量删除本质是循环执行单个删除
        for (Integer id : ids) {
            userMapper.deleteById(id);
        }
    }

    public User selectById(Integer id) {
        return userMapper.selectById(id);
    }

    public List<User> selectAll(User user) {
        List<User> list = userMapper.selectAll(user);
        // 列表和分页都不需要密码，查询结果里的摘要统一清掉再返回。
        clearPassword(list);
        return list;
    }

    public PageInfo<User> selectPage(User user, Integer pageNum, Integer pageSize) {
        // PageHelper 会拦截下一条查询 SQL，自动拼接分页
        PageHelper.startPage(pageNum, pageSize);
        // user.name 会传入 Mapper XML，用于动态查询
        List<User> list = userMapper.selectAll(user);
        // 列表页不展示密码，摘要没必要发到前端。
        clearPassword(list);
        // PageInfo 包装当前页数据和总条数
        return PageInfo.of(list);
    }

    /**
     * 登录
     */
    public User login(User user) {
        // 登录接口必须同时收到账号和原始密码。
        if (user == null || StrUtil.hasBlank(user.getUsername(), user.getPassword())) {
            throw new CustomException(ResultCodeEnum.PARAM_LOST_ERROR);
        }
        // username 来自登录表单，用它查询 user 表中的账号记录。
        User dbUser = userMapper.selectByUsername(user.getUsername());
        // 未查到账号时返回用户不存在的业务异常。
        if (ObjectUtil.isNull(dbUser)) {
            throw new CustomException(ResultCodeEnum.USER_NOT_EXIST_ERROR);
        }
        // 兼容初始化脚本中的旧明文密码，BCrypt 摘要以 $2 开头。
        boolean legacyPassword = !dbUser.getPassword().startsWith("$2");
        // 旧数据直接比较一次，新数据使用 BCrypt 校验页面提交的原始密码。
        boolean passwordMatches = legacyPassword
                ? dbUser.getPassword().equals(user.getPassword())
                : BCrypt.checkpw(user.getPassword(), dbUser.getPassword());
        // 两种校验都失败时返回账号或密码错误。
        if (!passwordMatches) {
            throw new CustomException(ResultCodeEnum.USER_ACCOUNT_ERROR);
        }
        // 旧明文密码首次登录成功后立即迁移为 BCrypt 摘要。
        if (legacyPassword) {
            dbUser.setPassword(BCrypt.hashpw(user.getPassword(), BCrypt.gensalt()));
            userMapper.updateById(dbUser);
        }
        // 用户 ID 写入 JWT audience，密码摘要作为 HMAC256 签名密钥。
        String token = TokenUtils.createToken(String.valueOf(dbUser.getId()), dbUser.getPassword());
        // token 作为非表字段返回给登录页保存。
        dbUser.setToken(token);
        // 密码摘要不返回给前端。登录成功后整个用户对象会被存进 localStorage，
        // 摘要留在里面没有任何用处，只会平白多一份暴露。
        dbUser.setPassword(null);
        return dbUser;
    }

    /**
     * 修改密码
     */
    public void updatePassword(User user) {
        // 当前用户从请求 Token 中取得，不能由前端指定需要修改密码的账号。
        User currentUser = TokenUtils.getCurrentUser();
        if (currentUser == null) {
            throw new CustomException(ResultCodeEnum.USER_NOT_LOGIN);
        }
        // 原密码和新密码都是该接口的必填参数。
        if (user == null || StrUtil.hasBlank(user.getPassword(), user.getNewPassword())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "原密码和新密码不能为空");
        }
        // 使用 Token 中的用户 ID 查询数据库记录。
        User dbUser = userMapper.selectById(currentUser.getId());
        // 用户不存在时抛出异常
        if (ObjectUtil.isNull(dbUser)) {
            throw new CustomException(ResultCodeEnum.USER_NOT_EXIST_ERROR);
        }
        // BCrypt 数据使用 checkpw 校验，同时兼容首次登录前的旧明文数据。
        boolean matches = dbUser.getPassword().startsWith("$2")
                ? BCrypt.checkpw(user.getPassword(), dbUser.getPassword())
                : user.getPassword().equals(dbUser.getPassword());
        if (!matches) {
            throw new CustomException(ResultCodeEnum.PARAM_PASSWORD_ERROR);
        }
        // 新密码通过 6～64 位校验后，以 BCrypt 摘要写回 user.password。
        validatePassword(user.getNewPassword());
        dbUser.setPassword(BCrypt.hashpw(user.getNewPassword(), BCrypt.gensalt()));
        // 更新 user 表
        userMapper.updateById(dbUser);
    }

    private void clearPassword(List<User> list) {
        for (User item : list) {
            item.setPassword(null);
        }
    }

    private void validatePassword(String password) {
        // 三个密码入口统一执行相同的长度限制。
        if (StrUtil.isBlank(password) || password.length() < 6 || password.length() > 64) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "密码长度必须为6到64位");
        }
    }

}
