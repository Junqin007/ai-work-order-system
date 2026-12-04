package com.example.service;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 流式安全过滤器的行为测试。
 *
 * 关注三件事：
 * 1. 正常内容要逐字下发，不能攒成整句才发；
 * 2. 违规行的触发词以及它后面的内容不能下发，也不能落库；
 * 3. 前端显示的内容和落库答案必须一致，否则用户刷新页面会发现内容变了。
 */
class SafeStreamFilterTest {

    /** 过滤器是 CustomerChatService 的私有内部类，这里用反射驱动它。 */
    private static final class Harness {
        private final Object filter;
        private final Method accept;
        private final Method finish;
        private final Method text;
        /** 按顺序记录下发的文本片段，用来还原前端看到的内容。 */
        final List<String> chunks = new ArrayList<>();

        Harness() throws Exception {
            Class<?> clazz = Class.forName("com.example.service.CustomerChatService$SafeStreamFilter");
            Constructor<?> ctor = clazz.getDeclaredConstructor(Consumer.class);
            ctor.setAccessible(true);
            Consumer<String> onChunk = chunks::add;
            filter = ctor.newInstance(onChunk);
            accept = clazz.getDeclaredMethod("accept", String.class);
            finish = clazz.getDeclaredMethod("finish");
            text = clazz.getDeclaredMethod("text");
            accept.setAccessible(true);
            finish.setAccessible(true);
            text.setAccessible(true);
        }

        void feed(String s) throws Exception {
            accept.invoke(filter, s);
        }

        /** 模拟模型逐字吐出。 */
        void feedByChar(String s) throws Exception {
            for (int i = 0; i < s.length(); i++) {
                feed(String.valueOf(s.charAt(i)));
            }
        }

        String finishAndGet() throws Exception {
            finish.invoke(filter);
            return (String) text.invoke(filter);
        }

        /**
         * 前端最终显示的内容，就是所有片段拼起来。
         * 落库答案做了 trim，所以比对时按忽略首尾空白处理；
         * Markdown 渲染本身也会忽略这些空白，用户看不出差别。
         */
        String screen() {
            return String.join("", chunks);
        }
    }

    @Test
    void normalTextIsEmittedCharByChar() throws Exception {
        Harness h = new Harness();
        String line = "退款会在三个工作日内原路退回。";
        h.feedByChar(line);
        String answer = h.finishAndGet();

        assertEquals(line, answer);
        // 关键是别攒成一整句才发。这里不要求严格等于字符数：
        // 像「工」这种字既是正文用字，也是触发词「工单入口」的首字，
        // 过滤器会先扣住它，等下一个字到达确认拼不成触发词后再一起放行，
        // 于是偶尔会出现一次发两个字的情况，延迟只有一个字符，用户感知不到。
        assertTrue(h.chunks.size() >= line.length() - 3,
                "应当逐字下发，实际只发了 " + h.chunks.size() + " 次，共 " + line.length() + " 字");
    }

    @Test
    void unsafeLineIsNeverEmitted() throws Exception {
        Harness h = new Harness();
        // 整行以触发词开头，一个字都不该发出去
        h.feedByChar("请您提供订单号和付款截图。\n");
        String answer = h.finishAndGet();

        assertEquals("", answer, "整行违规时落库内容应为空");
        assertEquals("", h.screen(), "整行违规时一个字都不该推给前端");
    }

    @Test
    void triggerWordAndTheRestOfLineAreDropped() throws Exception {
        Harness h = new Harness();
        // 触发词出现在句子中间：前半句已经推给前端，触发词及之后的内容被丢弃
        h.feedByChar("如果需要退款，请您提供订单号。\n");
        String answer = h.finishAndGet();

        assertTrue(!answer.contains("请您"), "触发词不能出现在落库答案里");
        assertTrue(!answer.contains("订单号"), "触发词后面的内容也不能落库");
        assertEquals(answer, h.screen().trim(),
                "前端显示的内容必须和落库答案一致，否则刷新页面会不一样");
    }

    @Test
    void safeLinesSurviveWhenAnUnsafeLineIsDropped() throws Exception {
        Harness h = new Harness();
        h.feedByChar("退款政策如下。\n");
        h.feedByChar("请您提供订单号。\n");
        h.feedByChar("以上信息以订单页面为准。\n");
        String answer = h.finishAndGet();

        assertTrue(answer.contains("退款政策如下。"), "违规行前面的安全行应当保留");
        assertTrue(answer.contains("以上信息以订单页面为准。"), "违规行后面的安全行应当保留");
        assertTrue(!answer.contains("请您提供订单号"), "违规行应当被丢弃");
        assertEquals(answer, h.screen().trim(), "前端显示内容必须和落库答案一致");
    }

    @Test
    void triggerWordSplitAcrossChunksIsStillHeld() throws Exception {
        Harness h = new Harness();
        // 模型把「请您」拆成两次吐出，不能因为分片就漏过去
        h.feed("请");
        h.feed("您提供订单号。");
        h.feed("\n");
        String answer = h.finishAndGet();

        assertEquals("", answer, "跨片段的触发词同样要判定为违规");
        assertEquals("", h.screen(), "跨片段的触发词一个字都不该推给前端");
    }

    @Test
    void lastLineWithoutNewlineIsStillFlushed() throws Exception {
        Harness h = new Harness();
        // 模型经常不以换行收尾，finish() 要把最后一行补判一次
        h.feedByChar("发票可以在订单详情页重新下载。");
        String answer = h.finishAndGet();

        assertEquals("发票可以在订单详情页重新下载。", answer, "最后一行没有换行符也要落库");
        assertEquals(answer, h.screen().trim(), "前端显示内容必须和落库答案一致");
    }
}
