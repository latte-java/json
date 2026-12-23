#
# Copyright (c) 2026 The Latte Project
#
# SPDX-License-Identifier: MIT
#
# One EC2 instance for running the benchmark suite, in a network of its own so that `tofu destroy` removes everything
# this creates. bench.sh in this directory drives it; see the usage at the top of that file.
#

terraform {
  required_version = ">= 1.6"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = ">= 5.0"
    }
  }
}

# --- Settings ---

locals {
  # Ubuntu 24.04 for arm64, from Canonical.
  ami_name = "ubuntu/images/hvm-ssd-gp3/ubuntu-noble-24.04-arm64-server-*"

  # us-east-2 is the only region this AWS organization allows, and c6g.metal is the cheapest Arm bare metal type it
  # offers. The instance type must be arm64 to match the AMI.
  instance_type = "c6g.metal"
  region        = "us-east-2"

  # Hours after boot at which the instance shuts itself down and terminates, whether or not the run finished. Caps the
  # cost of an instance nobody tore down.
  max_lifetime_hours = 8

  name = "latte-json-benchmarks"

  # Holds the JDK, the build caches, and the benchmark build.
  root_volume_gb = 20

  # An instance type is not offered in every zone of a region, so the subnet goes in the first one that has it.
  zone = sort(data.aws_ec2_instance_type_offerings.zones.locations)[0]
}

# --- Inputs ---
# The two values bench.sh makes at `up` and passes in.

variable "public_key" {
  description = "SSH public key allowed to log in as the ubuntu user."
  type        = string
}

variable "ssh_cidr" {
  description = "CIDR block allowed to reach port 22: the caller's public address as a /32."
  type        = string
}

# --- Provider ---

provider "aws" {
  region = local.region

  default_tags {
    tags = {
      Project = "latte-json-benchmarks"
    }
  }
}

# --- Lookups ---

data "aws_ami" "ubuntu" {
  most_recent = true
  owners      = ["099720109477"] # Canonical

  filter {
    name   = "name"
    values = [local.ami_name]
  }

  filter {
    name   = "architecture"
    values = ["arm64"]
  }

  filter {
    name   = "virtualization-type"
    values = ["hvm"]
  }
}

data "aws_ec2_instance_type_offerings" "zones" {
  location_type = "availability-zone"

  filter {
    name   = "instance-type"
    values = [local.instance_type]
  }
}

# --- Network ---

resource "aws_vpc" "benchmark" {
  cidr_block           = "10.43.0.0/16"
  enable_dns_hostnames = true
  enable_dns_support   = true

  tags = {
    Name = local.name
  }
}

resource "aws_internet_gateway" "benchmark" {
  vpc_id = aws_vpc.benchmark.id

  tags = {
    Name = local.name
  }
}

resource "aws_subnet" "benchmark" {
  vpc_id                  = aws_vpc.benchmark.id
  availability_zone       = local.zone
  cidr_block              = "10.43.0.0/24"
  map_public_ip_on_launch = true

  tags = {
    Name = local.name
  }
}

resource "aws_route_table" "benchmark" {
  vpc_id = aws_vpc.benchmark.id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.benchmark.id
  }

  tags = {
    Name = local.name
  }
}

resource "aws_route_table_association" "benchmark" {
  route_table_id = aws_route_table.benchmark.id
  subnet_id      = aws_subnet.benchmark.id
}

# SSH in from one address, anything out. The benchmarks run inside one JVM, so no benchmark port is opened.
resource "aws_security_group" "benchmark" {
  name_prefix = "${local.name}-"
  description = "SSH from the benchmark operator"
  vpc_id      = aws_vpc.benchmark.id

  ingress {
    description = "SSH"
    cidr_blocks = [var.ssh_cidr]
    from_port   = 22
    protocol    = "tcp"
    to_port     = 22
  }

  egress {
    description = "All outbound, for package and dependency downloads"
    cidr_blocks = ["0.0.0.0/0"]
    from_port   = 0
    protocol    = "-1"
    to_port     = 0
  }

  tags = {
    Name = local.name
  }
}

# --- Instance ---

resource "aws_key_pair" "benchmark" {
  key_name_prefix = "${local.name}-"
  public_key      = var.public_key
}

resource "aws_instance" "benchmark" {
  ami                         = data.aws_ami.ubuntu.id
  associate_public_ip_address = true
  instance_type               = local.instance_type
  key_name                    = aws_key_pair.benchmark.key_name
  subnet_id                   = aws_subnet.benchmark.id
  vpc_security_group_ids      = [aws_security_group.benchmark.id]

  # The shutdown that user-data.sh schedules then terminates the instance instead of leaving it stopped.
  instance_initiated_shutdown_behavior = "terminate"

  user_data = templatefile("${path.module}/user-data.sh", {
    max_lifetime_minutes = local.max_lifetime_hours * 60
  })
  user_data_replace_on_change = true

  metadata_options {
    http_tokens = "required"
  }

  root_block_device {
    delete_on_termination = true
    volume_size           = local.root_volume_gb
    volume_type           = "gp3"
  }

  # A newer AMI published while a run is in progress must not replace the instance on the next apply.
  lifecycle {
    ignore_changes = [ami]
  }

  tags = {
    Name = local.name
  }

  depends_on = [aws_route_table_association.benchmark]
}

# --- Outputs ---

output "ami_id" {
  value = aws_instance.benchmark.ami
}

output "availability_zone" {
  value = aws_instance.benchmark.availability_zone
}

output "instance_id" {
  value = aws_instance.benchmark.id
}

output "instance_type" {
  value = aws_instance.benchmark.instance_type
}

output "max_lifetime_hours" {
  value = local.max_lifetime_hours
}

output "public_ip" {
  value = aws_instance.benchmark.public_ip
}
