import os
from dataclasses import dataclass, field


@dataclass
class Settings:
    # LLM
    deepseek_api_key: str = field(default_factory=lambda: os.getenv("DEEPSEEK_API_KEY", ""))
    deepseek_base_url: str = field(default_factory=lambda: os.getenv("DEEPSEEK_BASE_URL", "https://api.deepseek.com/v1"))
    model_name: str = field(default_factory=lambda: os.getenv("AI_MODEL", "deepseek-chat"))
    temperature: float = field(default_factory=lambda: float(os.getenv("AI_TEMPERATURE", "0.3")))

    # MySQL
    mysql_host: str = field(default_factory=lambda: os.getenv("MYSQL_HOST", "127.0.0.1"))
    mysql_port: int = field(default_factory=lambda: int(os.getenv("MYSQL_PORT", "3306")))
    mysql_user: str = field(default_factory=lambda: os.getenv("MYSQL_USER", "root"))
    mysql_password: str = field(default_factory=lambda: os.getenv("MYSQL_PASSWORD", ""))
    mysql_database: str = field(default_factory=lambda: os.getenv("MYSQL_DATABASE", "hmdp"))

    # Redis
    redis_host: str = field(default_factory=lambda: os.getenv("REDIS_HOST", "127.0.0.1"))
    redis_port: int = field(default_factory=lambda: int(os.getenv("REDIS_PORT", "6379")))
    redis_db: int = field(default_factory=lambda: int(os.getenv("REDIS_DB", "0")))

    # Java 后端（领取优惠券等写操作走原有秒杀链路）
    java_base_url: str = field(default_factory=lambda: os.getenv("JAVA_BASE_URL", "http://127.0.0.1:8081"))

    # 服务
    host: str = field(default_factory=lambda: os.getenv("AI_HOST", "127.0.0.1"))
    port: int = field(default_factory=lambda: int(os.getenv("AI_PORT", "8000")))


settings = Settings()
