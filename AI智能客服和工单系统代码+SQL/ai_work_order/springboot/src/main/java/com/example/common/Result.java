package com.example.common;

public class Result {

    /** 业务状态码，前端使用 200、401、403 等值决定页面处理。 */
    private String code;
    /** 面向用户的结果提示，失败时由 ElMessage 展示。 */
    private String msg;
    /** Controller 返回的表格、详情或 AI 结果数据。 */
    private Object data;

    public Result() {

    }

    public static Result success() {
        // 无业务数据的成功操作统一返回 200 和“请求成功”。
        Result result = new Result();
        result.setCode("200");
        result.setMsg("请求成功");
        return result;
    }

    public static Result success(Object data) {
        // 先复用成功状态，再把 Controller 的业务结果放入 data。
        Result result = success();
        result.setData(data);
        return result;
    }

    public static Result error() {
        // 未识别的系统异常不暴露内部细节，统一返回 500。
        Result result = new Result();
        result.setCode("500");
        result.setMsg("系统异常");
        return result;
    }

    public static Result error(String code, String msg) {
        // CustomException 通过该方法保留具体业务错误码和提示。
        Result result = new Result();
        result.setCode(code);
        result.setMsg(msg);
        return result;
    }

    public static Result error(String msg) {
        Result result = new Result();
        result.setCode("500");
        result.setMsg(msg);
        return result;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getMsg() {
        return msg;
    }

    public void setMsg(String msg) {
        this.msg = msg;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }
}
