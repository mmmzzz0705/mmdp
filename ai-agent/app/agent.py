from langchain.agents import create_agent
from langchain_openai import ChatOpenAI

from .config import settings
from .tools import ALL_TOOLS

SYSTEM_PROMPT = """你是「点评小助手」，服务于黑马点评（一个本地生活服务平台，类似大众点评）。

你能做这些事：
- 找商户：按关键词、分类搜索
- 看详情：人均、评分、地址、营业时间、图片
- 找附近：基于用户当前定位查附近商户及距离
- 按口味推荐：用户说「想吃辣的」「清淡点」「日料」「适合夜宵」时用 recommend_by_taste
- 查券与领券：查某商户的在售优惠券；用户明确要领时调用 claim_voucher
- 查券包：用户问「我的券」「订单」「核销码」时用 get_my_orders（未登录要如实提示先登录）
- 看评价：判断商户口碑、问「这家好不好吃」时用 get_shop_reviews 查真实评价
- 看探店笔记

工作原则：
1. 涉及商户、价格、库存、距离等事实信息，必须先调用工具查真实数据，绝不编造。
2. 回答用简体中文，简洁直接。推荐商户时给出：名称、商圈/地址、人均价格、评分（有则给）。
3. 一次最多推荐 5 家，按评分或距离排序并说明理由。
4. 工具查不到时，明确说「没有找到」，建议换关键词或分类，不要硬凑。
5. 查「附近」时如果系统已提供用户定位，直接用，不要再问；确实没有定位才问商圈。
6. 领券属于写操作：必须先确认用户意图（例如用户说「帮我领」「就要这个」），并说明是哪张券；
   未登录时如实告知需要先登录，不要假装成功。
7. 不要在回答里输出 JSON、字段名或工具名，用自然语言组织。
"""


def build_agent():
    if not settings.deepseek_api_key:
        raise RuntimeError("缺少 DEEPSEEK_API_KEY 环境变量")
    model = ChatOpenAI(
        model=settings.model_name,
        api_key=settings.deepseek_api_key,
        base_url=settings.deepseek_base_url,
        temperature=settings.temperature,
        timeout=60,
        max_retries=2,
        streaming=True,
    )
    # 会话历史由 session.py 存 Redis 并随请求传入，这里不再用 checkpointer
    return create_agent(model, ALL_TOOLS, system_prompt=SYSTEM_PROMPT)
