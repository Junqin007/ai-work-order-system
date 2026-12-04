import axios from "axios";
import {ElMessage} from "element-plus";
import router from "@/router/index.js";

const request = axios.create({
    // 后端基础地址来自环境变量 VITE_BASE_URL
    baseURL: import.meta.env.VITE_BASE_URL,
    // 后台接口超时时间
    timeout: 30000
})

// request 拦截器
// 可以自请求发送前对请求做一些处理
request.interceptors.request.use(config => {
    // 后端默认接收 JSON 请求体
    config.headers['Content-Type'] = 'application/json;charset=utf-8';
    // 从 localStorage 读取当前登录用户
    let user = JSON.parse(localStorage.getItem("sys-user") || '{}')
    // 把登录接口返回的 token 放入请求头
    config.headers['token'] = user.token || ''
    return config
}, error => {
    return Promise.reject(error)
});

// response 拦截器
// 可以在接口响应后统一处理结果
request.interceptors.response.use(
    response => {
        // 后端统一返回的数据都在 response.data 中
        let res = response.data;
        // 如果是返回的文件，直接返回文件流
        if (response.config.responseType === 'blob') {
            return res
        }
        // Token 校验失败时，后端返回 code=401
        if (res.code === '401') {
            ElMessage.error(res.msg)
            // 清除失效登录态，避免登录页继续读取旧 Token。
            localStorage.removeItem('sys-user')
            router.push('/login')
        }
        // 兼容服务端返回字符串的情况
        if (typeof res === 'string') {
            res = res ? JSON.parse(res) : res
        }
        return res;
    },
    error => {
        // 请求没有收到 HTTP 响应时提示后端连接失败。
        if (!error.response) {
            ElMessage.error('网络连接失败，请确认后端服务已启动')
        } else if (error.response.status === 404) {
            // HTTP 404 提示接口不存在。
            ElMessage.error('未找到请求接口')
        } else if (error.response.status === 500) {
            // HTTP 500 提示后端系统异常
            ElMessage.error('系统异常，请查看后端控制台报错')
        } else {
            console.error(error.message)
        }
        return Promise.reject(error)
    }
)

export default request
